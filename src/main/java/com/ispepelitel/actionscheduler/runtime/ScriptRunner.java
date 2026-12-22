package com.ispepelitel.actionscheduler.runtime;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.Condition;
import com.ispepelitel.actionscheduler.model.KeyNames;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.model.ScriptSettings;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tick-driven interpreter for scripts. Pure logic: all effects go through an {@link InputSink},
 * so the whole timeline is unit-testable.
 *
 * <p>Timing model: one call to {@link #tick()} is one game tick (1/20 s). A block that takes
 * N ticks occupies ticks t..t+N-1 and the next block starts at tick t+N. Instant blocks
 * (press, release, look, instant turn) take no time.</p>
 *
 * <p>Parts ("When started" stacks) run in parallel like Scratch scripts. With
 * {@link ScriptSettings.RepeatMode#ALL_PARTS} the whole set of parts restarts once every part
 * has finished, {@code repeatCount} times (0 = forever).</p>
 */
public final class ScriptRunner {
    public static final int TICKS_PER_SECOND = 20;
    /** Hard cap on instant blocks executed by one part in one tick (runaway loop guard). */
    public static final int MAX_STEPS_PER_TICK = 1000;

    public enum StopReason { FINISHED, USER, STOP_BLOCK, WORLD_LEFT, ERROR, SERVER_POLICY }

    public interface Listener {
        void onStopped(StopReason reason, String detail);

        /** A block was skipped because the server does not allow its feature. */
        default void onBlocked(BlockKind kind, String feature) { }
    }

    /** Server feature a block needs (see {@link WorldProbe#allowed}), or null. */
    /** Like {@link #featureOf(BlockKind)}, but looking at a chest is about containers, not aim assist. */
    public static String featureOf(ActionBlock block) {
        if (block.kind() == BlockKind.LOOK_AT_NEAREST && isContainerTarget(block.value())) return "containers";
        return featureOf(block.kind());
    }

    static boolean isContainerTarget(String filter) {
        String f = filter == null ? "" : filter.strip().toLowerCase(java.util.Locale.ROOT);
        return f.equals("chest") || f.equals("container") || f.equals("сундук");
    }

    public static String featureOf(BlockKind kind) {
        return switch (kind) {
            case ATTACK_NEAREST -> "combat";
            case LOOK_AT_NEAREST -> "aim";
            case OPEN_CONTAINER, DEPOSIT_ITEMS, WITHDRAW_ITEMS, TAKE_ITEM -> "containers";
            case EQUIP_OFFHAND -> "inventory";
            case GO_TO -> "movement";
            case SEND_CHAT -> "chat";
            default -> null;
        };
    }

    /** Longest reach used by "Hit nearest mob" (blocks); vanilla survival reach is 3. */
    public static final double ATTACK_REACH = 3.0;
    /** Fastest the camera turns while aiming at something (degrees per tick). */
    public static final double AIM_MAX_STEP = 12.0;
    /** Ticks between two shift-clicks when moving items (a quick human pace). */
    public static final int TRANSFER_INTERVAL_TICKS = 2;

    private final InputSink sink;
    private final WorldProbe probe;
    private Listener listener;
    /** Parts started by event hats ("When key pressed"...), with their last trigger state. */
    private final List<List<ActionBlock>> eventParts = new ArrayList<>();
    private final List<PartThread> eventThreads = new ArrayList<>();
    private boolean[] eventWasTrue = new boolean[0];
    /** Tick at which a triggered event part starts (after the reaction delay), or -1. */
    private long[] eventStartAt = new long[0];
    /** Health of the last few ticks: conditions see it with a human delay (see {@link #REACTION_TICKS}). */
    private final java.util.ArrayDeque<Float> healthHistory = new java.util.ArrayDeque<>();

    /**
     * Fair play: scripts react to the world like a person, not like a cheat. Health checks see the
     * health of {@code REACTION_TICKS} ago, and world triggers (health, player near, full inventory,
     * chat) start their part after a random delay of {@code REACTION_MIN..REACTION_MAX} ticks.
     * So a script cannot, for example, swap a totem the very tick the player is hurt.
     */
    public static final int REACTION_TICKS = 6;
    public static final int REACTION_MIN = 6;
    public static final int REACTION_MAX = 12;
    private boolean cyclesFinished;
    private final java.util.Set<String> broadcastsNow = new java.util.HashSet<>();
    private final java.util.Set<String> broadcastsNext = new java.util.HashSet<>();
    private final java.util.Random random = new java.util.Random();
    /** Chat lines received since the last tick / being handled this tick. */
    private final List<String[]> chatNext = new ArrayList<>();
    private final List<String[]> chatNow = new ArrayList<>();
    /** Earliest tick the next chat message may be sent (servers kick for spam). */
    private long nextChatTick;
    private boolean walkUsed;
    /** Minimum ticks between two messages sent by "Send to chat". */
    public static final int CHAT_INTERVAL_TICKS = 20;
    /** How close (blocks, horizontally) "Walk to point" has to get. */
    public static final double GO_TO_PRECISION = 0.12;

    private boolean active;
    private boolean paused;
    private int countdown;
    private long elapsedTicks;
    private int cyclesDone;
    private int cyclesTotal;
    private String scriptName = "";
    private ScriptSettings.CameraMode cameraMode = ScriptSettings.CameraMode.BOTH;
    private final List<List<ActionBlock>> parts = new ArrayList<>();
    private final List<PartThread> threads = new ArrayList<>();
    /** Key name -> number of holders (parts can hold the same key). Insertion order kept for re-press. */
    private final Map<String, Integer> held = new LinkedHashMap<>();
    private ActionBlock lastExecuted;
    private long cycleStartTick;

    public ScriptRunner(InputSink sink) {
        this(sink, WorldProbe.NONE);
    }

    public ScriptRunner(InputSink sink, WorldProbe probe) {
        this.sink = sink;
        this.probe = probe;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /**
     * Starts a run on a private copy of the document, so editing while it runs is safe.
     *
     * @param onlyStackId run only this stack (selected-part mode); null runs every part
     * @return null on success, otherwise a translation key describing why nothing started
     */
    public String start(ScriptDocument document, String onlyStackId, int countdownTicks) {
        stop(StopReason.USER, null, false);
        ScriptDocument doc = document.copy();
        ScriptSettings settings = doc.settings();
        parts.clear();
        eventParts.clear();
        eventThreads.clear();
        List<BlockStack> stacks = new ArrayList<>(doc.stacks());
        stacks.sort(Comparator.comparingDouble(BlockStack::y).thenComparingDouble(BlockStack::x));
        if (onlyStackId != null) {
            for (BlockStack s : stacks) if (s.id().equals(onlyStackId)) parts.add(s.blocks());
            if (parts.isEmpty()) return "message.action_scheduler.no_part_selected";
        } else {
            boolean anyHat = false;
            for (BlockStack s : stacks) {
                if (!s.startsWithHat()) continue;
                anyHat = true;
                if (s.blocks().get(0).kind().isEventHat()) eventParts.add(s.blocks());
                else parts.add(s.blocks());
            }
            if (!anyHat) {
                // Friendly fallback: no hat block anywhere, so run every stack.
                for (BlockStack s : stacks) parts.add(s.blocks());
            }
        }
        if (parts.isEmpty() && eventParts.isEmpty()) return "message.action_scheduler.nothing_to_run";
        eventWasTrue = new boolean[eventParts.size()];
        eventStartAt = new long[eventParts.size()];
        java.util.Arrays.fill(eventStartAt, -1);
        healthHistory.clear();
        // nothing from a previous run may leak into this one
        nextChatTick = 0;
        broadcastsNow.clear();
        broadcastsNext.clear();
        chatNow.clear();
        chatNext.clear();
        for (int i = 0; i < eventParts.size(); i++) eventThreads.add(null);
        cyclesFinished = parts.isEmpty();
        scriptName = doc.name();
        cameraMode = settings.cameraMode();
        cyclesTotal = settings.repeatCount();
        cyclesDone = 0;
        elapsedTicks = 0;
        countdown = Math.max(0, countdownTicks);
        paused = false;
        active = true;
        lastExecuted = null;
        startCycle();
        return null;
    }

    private void startCycle() {
        threads.clear();
        cycleStartTick = elapsedTicks;
        for (List<ActionBlock> part : parts) threads.add(new PartThread(part));
    }

    /** Requests a stop from outside (stop key, stop button). */
    public void stop(StopReason reason, String detail) {
        stop(reason, detail, true);
    }

    private void stop(StopReason reason, String detail, boolean notify) {
        if (!active) return;
        active = false;
        paused = false;
        releaseAllHeld();
        if (walkUsed) {
            sink.walk(false, false, false);
            walkUsed = false;
        }
        sink.expectContainer(false);
        threads.clear();
        parts.clear();
        eventParts.clear();
        eventThreads.clear();
        if (notify && listener != null) listener.onStopped(reason, detail);
    }

    /**
     * Pauses or resumes. While paused the timeline does not advance and held keys are let go;
     * they are pressed again on resume (without counting as new clicks).
     */
    public void setPaused(boolean paused) {
        if (!active || this.paused == paused) return;
        this.paused = paused;
        if (paused) {
            for (String key : held.keySet()) sink.release(key);
        } else {
            for (String key : held.keySet()) sink.press(key, false);
        }
    }

    /** Advances one game tick. */
    public void tick() {
        if (!active || paused) return;
        if (countdown > 0) {
            countdown--;
            return;
        }
        if (!probe.allowed("scripts")) {
            stop(StopReason.SERVER_POLICY, null);
            return;
        }
        elapsedTicks++;
        healthHistory.addLast(probe.health());
        // keep REACTION_TICKS + 1 samples, so the oldest is exactly REACTION_TICKS old
        while (healthHistory.size() > REACTION_TICKS + 1) healthHistory.removeFirst();
        pollEvents();
        if (!tickThreads()) return;
        if (!cyclesFinished && allDone()) {
            cyclesDone++;
            if (cyclesTotal == 0 || cyclesDone < cyclesTotal) {
                boolean tookTime = cycleStartTick < elapsedTicks;
                // Keys left down by the finished cycle are let go; anything the next cycle presses
                // in this same tick is pressed again before the game reads input, so a held key
                // does not flicker between cycles.
                if (!eventPartRunning()) releaseAllHeld();
                startCycle();
                // Start the next cycle in the same tick, unless the cycle took no time at all
                // (then wait a tick, so an instant script cannot freeze the game).
                // (event parts already had their tick)
                if (tookTime && !tickMainThreads()) return;
            } else if (eventParts.isEmpty()) {
                stop(StopReason.FINISHED, null);
            } else {
                // Event parts keep listening until the player stops the run.
                cyclesFinished = true;
            }
        }
        // Only "When I receive" parts left and nobody can send them anything: the run is over.
        if (active && cyclesFinished && onlyMessageEvents() && !eventPartRunning() && broadcastsNext.isEmpty()) {
            stop(StopReason.FINISHED, null);
        }
    }

    private boolean onlyMessageEvents() {
        for (List<ActionBlock> part : eventParts) if (part.get(0).kind() != BlockKind.WHEN_RECEIVE) return false;
        return true;
    }

    /** Starts event parts whose trigger just became true (and that are not already running). */
    private void pollEvents() {
        broadcastsNow.clear();
        broadcastsNow.addAll(broadcastsNext);
        broadcastsNext.clear();
        chatNow.clear();
        chatNow.addAll(chatNext);
        chatNext.clear();
        for (int i = 0; i < eventParts.size(); i++) {
            ActionBlock hat = eventParts.get(i).get(0);
            boolean now = switch (hat.kind()) {
                case WHEN_KEY -> probe.keyDown(hat.value());
                case WHEN_PLAYER_NEAR -> probe.nearestPlayerDistance() <= hat.number();
                case WHEN_HEALTH_BELOW -> probe.health() < hat.number();
                case WHEN_RECEIVE -> broadcastsNow.contains(hat.value());
                case WHEN_CHAT -> chatMatches(hat);
                case WHEN_INVENTORY_FULL -> probe.freeSlots() == 0;
                default -> false;
            };
            // a message is an event in itself; the other triggers fire when they become true
            boolean rising = now && (hat.kind() == BlockKind.WHEN_RECEIVE || hat.kind() == BlockKind.WHEN_CHAT
                    || !eventWasTrue[i]);
            eventWasTrue[i] = now;
            PartThread running = eventThreads.get(i);
            boolean idle = running == null || running.done;
            if (rising && idle && eventStartAt[i] < 0) {
                eventStartAt[i] = needsReaction(hat.kind())
                        ? elapsedTicks + REACTION_MIN + random.nextInt(REACTION_MAX - REACTION_MIN + 1)
                        : elapsedTicks;
            }
            if (eventStartAt[i] >= 0 && elapsedTicks >= eventStartAt[i]) {
                eventStartAt[i] = -1;
                eventThreads.set(i, new PartThread(eventParts.get(i)));
            }
        }
    }

    /** Triggers that react to the world wait a human reaction time; keys and messages do not. */
    static boolean needsReaction(BlockKind hat) {
        return hat == BlockKind.WHEN_HEALTH_BELOW || hat == BlockKind.WHEN_PLAYER_NEAR
                || hat == BlockKind.WHEN_INVENTORY_FULL || hat == BlockKind.WHEN_CHAT;
    }

    /** Health as the player "noticed" it: {@link #REACTION_TICKS} ago (or the oldest value known). */
    float perceivedHealth() {
        Float h = healthHistory.peekFirst();
        return h == null ? probe.health() : h;
    }

    /**
     * A chat line arrived (client thread). {@code privateMessage}: a whisper / private message.
     * Ignored while no script runs.
     */
    public void onChat(String text, boolean privateMessage) {
        if (!active || text == null) return;
        if (chatNext.size() < 64) chatNext.add(new String[]{text, privateMessage ? "1" : "0"});
    }

    private boolean chatMatches(ActionBlock hat) {
        String want = hat.value() == null ? "" : hat.value().strip().toLowerCase(java.util.Locale.ROOT);
        boolean onlyPrivate = hat.number() >= 0.5;
        for (String[] line : chatNow) {
            if (onlyPrivate && !"1".equals(line[1])) continue;
            if (want.isEmpty() || line[0].toLowerCase(java.util.Locale.ROOT).contains(want)) return true;
        }
        return false;
    }

    private boolean eventPartRunning() {
        for (long at : eventStartAt) if (at >= 0) return true;
        for (PartThread t : eventThreads) if (t != null && !t.done) return true;
        return false;
    }

    /** Evaluates the condition slot of an If / Wait until / Repeat until block (empty slot = false). */
    boolean check(ActionBlock host) {
        if (!host.slotA().isEmpty()) return eval(host.slotA().get(0));
        return host.condition() != null && test(host); // a block built in code with a direct condition
    }

    /** Evaluates a condition block, including "and", "or" and "not". */
    boolean eval(ActionBlock b) {
        return switch (b.kind()) {
            case AND -> !b.slotA().isEmpty() && !b.slotB().isEmpty() && eval(b.slotA().get(0)) && eval(b.slotB().get(0));
            case OR -> (!b.slotA().isEmpty() && eval(b.slotA().get(0))) || (!b.slotB().isEmpty() && eval(b.slotB().get(0)));
            case NOT -> b.slotA().isEmpty() || !eval(b.slotA().get(0));
            default -> test(b);
        };
    }

    /** Checks one condition with the block's own parameters. */
    boolean test(ActionBlock b) {
        Condition c = b.condition();
        if (c == null) return false;
        return switch (c) {
            case ON_GROUND -> probe.onGround();
            case IN_WATER -> probe.inWater();
            case SNEAKING -> probe.sneaking();
            case HEALTH_BELOW -> perceivedHealth() < b.number();
            case FOOD_BELOW -> probe.food() < b.number();
            case PLAYER_NEAR -> probe.nearestPlayerDistance() <= b.number();
            case KEY_DOWN -> probe.keyDown(b.value());
            case HAS_ITEM -> probe.hasItem(b.value());
            case LOOKING_AT -> probe.lookingAtMatches(b.value());
            case CHANCE -> random.nextDouble() * 100 < b.number();
            case HOLDING -> probe.heldMatches(b.value());
            case INVENTORY_FULL -> probe.freeSlots() == 0;
            case FREE_SLOTS_BELOW -> probe.freeSlots() < b.number();
            case CONTAINER_OPEN -> probe.containerOpen();
            case MOB_NEAR -> probe.nearestEntity(b.value(), b.number()) != null;
            case OFFHAND_HOLDING -> probe.offhandMatches(b.value());
        };
    }

    /** Advances only the main parts one tick. Returns false if a STOP block ended the run. */
    private boolean tickMainThreads() {
        for (int i = 0; i < threads.size(); i++) {
            threads.get(i).tick();
            if (!active) return false;
        }
        return true;
    }

    /** Advances every part one tick. Returns false if a STOP block ended the run. */
    private boolean tickThreads() {
        // Index loop: a STOP block clears the thread list while we iterate.
        for (int i = 0; i < threads.size(); i++) {
            threads.get(i).tick();
            if (!active) return false;
        }
        for (int i = 0; i < eventThreads.size(); i++) {
            PartThread t = eventThreads.get(i);
            if (t == null) continue;
            t.tick();
            if (!active) return false;
        }
        return true;
    }

    private boolean allDone() {
        for (PartThread t : threads) if (!t.done) return false;
        return true;
    }

    private void press(String key, boolean click) {
        int n = held.getOrDefault(key, 0);
        held.put(key, n + 1);
        if (n == 0) sink.press(key, click);
        else if (click) sink.press(key, true);
    }

    private void release(String key) {
        Integer n = held.get(key);
        if (n == null) return;
        if (n <= 1) {
            held.remove(key);
            sink.release(key);
        } else {
            held.put(key, n - 1);
        }
    }

    private void releaseAllHeld() {
        for (String key : new ArrayList<>(held.keySet())) sink.release(key);
        held.clear();
    }

    static double wrap(double deg) {
        double d = deg % 360.0;
        if (d >= 180.0) d -= 360.0;
        if (d < -180.0) d += 360.0;
        return d;
    }

    private static int ticksOf(double seconds) {
        if (!(seconds > 0)) return 0;
        return (int) Math.min(Integer.MAX_VALUE / 2, Math.round(seconds * TICKS_PER_SECOND));
    }

    // ---------------------------------------------------------------- per-part interpreter

    private static final class Frame {
        final List<ActionBlock> seq;
        int index;
        /** Remaining iterations after the current one; -1 = forever, 0 = this is the last. */
        int remaining;
        final boolean loop;
        long iterationStart;
        /** REPEAT_UNTIL: the loop ends as soon as this block's condition is true. */
        ActionBlock until;

        Frame(List<ActionBlock> seq, boolean loop, int remaining, long now) {
            this.seq = seq;
            this.loop = loop;
            this.remaining = remaining;
            this.iterationStart = now;
        }
    }

    /** A block that runs over several ticks. {@code step} returns true when it is finished. */
    private interface Op {
        boolean step();
    }

    private final class PartThread {
        final Deque<Frame> frames = new ArrayDeque<>();
        int waitTicks;
        int turnTicksLeft;
        double turnYaw;
        double turnPitch;
        String releaseAfterWait;
        boolean done;
        ActionBlock walkTarget;
        /** A block that takes several ticks (open chest, move items, aim, hit); null when none. */
        Op op;
        int walkTicksLeft;
        double[] lastPos;
        int stuckTicks;

        PartThread(List<ActionBlock> seq) {
            frames.push(new Frame(seq, false, 0, elapsedTicks));
        }

        void tick() {
            if (done) return;
            if (walkTarget != null) {
                walkStep();
                if (walkTarget != null) return;
            }
            if (op != null) {
                if (!op.step()) return;
                op = null;
                if (waitTicks > 0) return;
            }
            if (turnTicksLeft > 0) {
                turnTicksLeft--;
                applyTurn(turnYaw, turnPitch);
            }
            if (waitTicks > 0) {
                waitTicks--;
                if (waitTicks > 0) return;
                if (releaseAfterWait != null) {
                    release(releaseAfterWait);
                    releaseAfterWait = null;
                }
            }
            run();
        }

        /** Executes blocks until one of them needs time, the part ends, or the guard trips. */
        void run() {
            int steps = 0;
            while (active && !done && waitTicks == 0 && walkTarget == null && op == null) {
                if (++steps > MAX_STEPS_PER_TICK) {
                    waitTicks = 1; // yield: the game must keep running
                    return;
                }
                Frame f = frames.peek();
                if (f == null) {
                    done = true;
                    return;
                }
                if (f.index >= f.seq.size()) {
                    if (f.until != null && check(f.until)) {
                        frames.pop();
                        continue;
                    }
                    if (f.loop && f.remaining != 0) {
                        if (f.remaining > 0) f.remaining--;
                        f.index = 0;
                        if (f.iterationStart == elapsedTicks) {
                            // Scratch yields once per loop iteration that took no time:
                            // the next iteration starts on the next tick.
                            f.iterationStart = elapsedTicks + 1;
                            waitTicks = 1;
                            return;
                        }
                        f.iterationStart = elapsedTicks;
                        continue;
                    }
                    frames.pop();
                    continue;
                }
                execute(f.seq.get(f.index++));
            }
        }

        void execute(ActionBlock b) {
            lastExecuted = b;
            String feature = featureOf(b);
            if (feature != null && !probe.allowed(feature)) {
                if (listener != null) listener.onBlocked(b.kind(), feature);
                return;
            }
            switch (b.kind()) {
                case EVENT_START, WHEN_KEY, WHEN_PLAYER_NEAR, WHEN_HEALTH_BELOW, WHEN_RECEIVE, WHEN_CHAT -> { }
                case COND_ON_GROUND, COND_IN_WATER, COND_SNEAKING, COND_HEALTH_BELOW, COND_FOOD_BELOW, COND_HOLDING,
                     COND_HAS_ITEM, COND_LOOKING_AT, COND_PLAYER_NEAR, COND_KEY_DOWN, COND_CHANCE, AND, OR, NOT,
                     COND_INVENTORY_FULL, COND_FREE_SLOTS_BELOW, COND_CONTAINER_OPEN, COND_MOB_NEAR,
                     WHEN_INVENTORY_FULL, COND_OFFHAND -> { }
                case EQUIP_OFFHAND -> {
                    if (!probe.offhandMatches(b.value())) {
                        double lo = Math.min(b.number(), b.number2());
                        double hi = Math.max(b.number(), b.number2());
                        lo = Math.max(lo, ActionBlock.MIN_REACTION_SECONDS);
                        hi = Math.max(hi, lo);
                        startOp(new EquipOffhandOp(b.value(), ticksOf(lo + random.nextDouble() * (hi - lo))));
                    }
                }
                case OPEN_CONTAINER -> startOp(new OpenContainerOp(b.number()));
                case DEPOSIT_ITEMS -> startOp(new TransferOp(b.value(), true, b.number2() >= 0.5, 0));
                case WITHDRAW_ITEMS -> startOp(new TransferOp(b.value(), false, false, (int) Math.round(b.number())));
                case CLOSE_CONTAINER -> {
                    sink.closeContainer();
                    sink.expectContainer(false);
                    waitTicks = 1;
                }
                case LOOK_AT_NEAREST -> startOp(new AimOp(b.value(), b.number(), ticksOf(b.duration())));
                case ATTACK_NEAREST -> startOp(new AttackOp(b.value(), Math.min(b.number(), ATTACK_REACH)));
                case SEND_CHAT -> {
                    if (elapsedTicks < nextChatTick) {
                        frames.peek().index--; // try again when sending is allowed
                        waitTicks = (int) (nextChatTick - elapsedTicks);
                    } else if (b.value() != null && !b.value().isBlank()) {
                        sink.sendChat(b.value().strip());
                        nextChatTick = elapsedTicks + CHAT_INTERVAL_TICKS;
                    }
                }
                case GO_TO -> {
                    walkTarget = b;
                    walkTicksLeft = Math.max(1, ticksOf(b.duration() > 0 ? b.duration() : 10));
                    lastPos = null;
                    stuckTicks = 0;
                    walkUsed = true;
                    walkStep();
                }
                case WAIT_RANDOM -> {
                    double lo = Math.min(b.number(), b.number2());
                    double hi = Math.max(b.number(), b.number2());
                    waitTicks = ticksOf(lo + random.nextDouble() * (hi - lo));
                }
                case SELECT_SLOT -> sink.selectSlot((int) Math.round(b.number()) - 1);
                case TAKE_ITEM -> {
                    sink.takeItem(b.value(), (int) Math.round(b.number()) - 1);
                    waitTicks = 2; // let the server apply the inventory change
                }
                case SAY -> {
                    int ticks = ticksOf(b.number());
                    sink.say(b.value(), Math.max(ticks, 20));
                    waitTicks = ticks;
                }
                case BROADCAST -> broadcastsNext.add(b.value());
                case WAIT_UNTIL -> {
                    if (!check(b)) {
                        // check again next tick
                        frames.peek().index--;
                        waitTicks = 1;
                    }
                }
                case IF -> {
                    if (check(b) && !b.children().isEmpty()) frames.push(new Frame(b.children(), false, 0, elapsedTicks));
                }
                case IF_ELSE -> {
                    List<ActionBlock> body = check(b) ? b.children() : b.elseChildren();
                    if (!body.isEmpty()) frames.push(new Frame(body, false, 0, elapsedTicks));
                }
                case REPEAT_UNTIL -> {
                    if (!check(b)) {
                        Frame loop = new Frame(b.children(), true, -1, elapsedTicks);
                        loop.until = b;
                        frames.push(loop);
                    }
                }
                case CAMERA_LOOK_AT -> lookAt(b);
                case WAIT -> waitTicks = ticksOf(b.number());
                case KEY_TAP -> tap(b.value());
                case MOUSE_CLICK -> tap(KeyNames.mouseButtonKey(b.value()));
                case KEY_HOLD -> {
                    int ticks = ticksOf(b.number());
                    if (ticks <= 0) {
                        tap(b.value());
                    } else {
                        press(b.value(), true);
                        releaseAfterWait = b.value();
                        waitTicks = ticks;
                    }
                }
                case KEY_PRESS -> press(b.value(), true);
                case KEY_RELEASE -> release(b.value());
                case CAMERA_TURN -> {
                    int ticks = ticksOf(b.duration());
                    if (ticks <= 0) {
                        applyTurn(b.number(), b.number2());
                    } else {
                        turnYaw = b.number() / ticks;
                        turnPitch = b.number2() / ticks;
                        applyTurn(turnYaw, turnPitch);
                        turnTicksLeft = ticks - 1;
                        waitTicks = ticks;
                    }
                }
                case CAMERA_LOOK -> {
                    sink.look(cameraMode.yaw() ? b.number() : Double.NaN, cameraMode.pitch() ? b.number2() : Double.NaN);
                    waitTicks = 1; // the camera is set at the end of the tick: later blocks see the new view
                }
                case REPEAT -> {
                    if (!b.children().isEmpty() && b.repeatCount() > 0) {
                        frames.push(new Frame(b.children(), true, b.repeatCount() - 1, elapsedTicks));
                    }
                }
                case REPEAT_FOREVER -> {
                    if (b.children().isEmpty()) {
                        // An empty forever loop just idles until stopped, like Scratch.
                        frames.push(new Frame(List.of(), true, -1, elapsedTicks));
                    } else {
                        frames.push(new Frame(b.children(), true, -1, elapsedTicks));
                    }
                }
                case STOP -> ScriptRunner.this.stop(StopReason.STOP_BLOCK, null);
            }
        }

        /** Aims at world point (number, number2, number3), smoothly over the block's duration. */
        void lookAt(ActionBlock b) {
            double[] eye = probe.eyePosition();
            if (eye == null) return;
            double dx = b.number() - eye[0];
            double dy = b.number2() - eye[1];
            double dz = b.number3() - eye[2];
            if (dx * dx + dy * dy + dz * dz < 1e-6) return;
            double targetYaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
            double targetPitch = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
            int ticks = ticksOf(b.duration());
            if (ticks <= 0) {
                sink.look(cameraMode.yaw() ? targetYaw : Double.NaN, cameraMode.pitch() ? targetPitch : Double.NaN);
                waitTicks = 1; // the camera is set at the end of the tick: a click right after must see it
                return;
            }
            double dYaw = wrap(targetYaw - probe.yaw());
            double dPitch = targetPitch - probe.pitch();
            turnYaw = dYaw / ticks;
            turnPitch = dPitch / ticks;
            applyTurn(turnYaw, turnPitch);
            turnTicksLeft = ticks - 1;
            waitTicks = ticks;
        }

        /** One tick of "Walk to point": face the point, walk, sneak near it, jump when stuck. */
        void walkStep() {
            ActionBlock t = walkTarget;
            double[] pos = probe.position();
            if (t == null) return;
            if (pos == null) {
                stopWalking();
                return;
            }
            double dx = t.number() - pos[0];
            double dz = t.number3() - pos[2];
            double dist = Math.hypot(dx, dz);
            if (dist <= GO_TO_PRECISION || walkTicksLeft-- <= 0) {
                stopWalking();
                return;
            }
            sink.look(Math.toDegrees(Math.atan2(dz, dx)) - 90.0, Double.NaN);
            if (lastPos != null && Math.hypot(pos[0] - lastPos[0], pos[2] - lastPos[2]) < 0.01) stuckTicks++;
            else stuckTicks = 0;
            lastPos = pos;
            boolean jump = stuckTicks >= 6;
            if (jump) stuckTicks = 0;
            sink.walk(true, dist < 1.0, jump);
        }

        void startOp(Op o) {
            op = o;
            if (op.step()) op = null; // finished at once (nothing to do)
        }

        /**
         * Turns the camera toward a point at a human pace (a share of the remaining angle, at most
         * {@link #AIM_MAX_STEP} degrees per tick). Returns true once the crosshair points at it.
         */
        boolean turnToward(double x, double y, double z) {
            double[] eye = probe.eyePosition();
            if (eye == null) return false;
            double dx = x - eye[0], dy = y - eye[1], dz = z - eye[2];
            double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
            double pitch = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
            double dYaw = wrap(yaw - probe.yaw());
            double dPitch = pitch - probe.pitch();
            if (Math.abs(dYaw) <= 1.5 && Math.abs(dPitch) <= 1.5) return true;
            sink.turn(step(dYaw), step(dPitch));
            return false;
        }

        private double step(double d) {
            double s = d * 0.45;
            if (Math.abs(s) < 1.0) s = Math.signum(d) * Math.min(1.0, Math.abs(d));
            return Math.max(-AIM_MAX_STEP, Math.min(AIM_MAX_STEP, s));
        }

        /** Aim at the nearest chest, press "use", wait until it opens. */
        final class OpenContainerOp implements Op {
            final double radius;
            double[] target;
            int ticks;
            int phase; // 0 aim, 1 key down, 2 wait for the screen
            String key;

            OpenContainerOp(double radius) { this.radius = radius; }

            public boolean step() {
                if (phase == 0) {
                    if (target == null) {
                        target = probe.nearestContainer(radius);
                        if (target == null) return true; // no chest in reach: skip
                    }
                    boolean aimed = turnToward(target[0], target[1], target[2]);
                    // never press "use" blindly: if the aim cannot settle, give up instead of using the held item
                    if (!aimed && ++ticks > 30) return true;
                    if (aimed) {
                        sink.expectContainer(true);
                        key = sink.actionKey("use");
                        ScriptRunner.this.press(key, true);
                        phase = 1;
                        ticks = 0;
                    }
                    return false;
                }
                if (phase == 1) {
                    ScriptRunner.this.release(key);
                    phase = 2;
                }
                if (probe.containerOpen()) return true;
                if (++ticks > 40) {
                    sink.expectContainer(false);
                    return true;
                }
                return false;
            }
        }

        /** Waits a human reaction time, then swaps the item into the offhand (if it is still needed). */
        final class EquipOffhandOp implements Op {
            final String filter;
            int delay;

            EquipOffhandOp(String filter, int delayTicks) {
                this.filter = filter == null ? "" : filter;
                this.delay = Math.max(1, delayTicks);
            }

            public boolean step() {
                // the first step runs in the tick the block starts: count it, so the minimum really holds
                if (delay-- > 0) return false;
                if (!probe.offhandMatches(filter)) sink.equipOffhand(filter);
                return true;
            }
        }

        /** Shift-click matching items between the open container and the inventory, one per few ticks. */
        final class TransferOp implements Op {
            final String filter;
            final boolean into;
            final boolean keepHotbar;
            final int limit;
            int moved;
            int cooldown;

            TransferOp(String filter, boolean into, boolean keepHotbar, int limit) {
                this.filter = filter == null ? "" : filter;
                this.into = into;
                this.keepHotbar = keepHotbar;
                this.limit = limit;
            }

            public boolean step() {
                if (!probe.containerOpen()) return true;
                if (cooldown > 0) {
                    cooldown--;
                    return false;
                }
                if (limit > 0 && moved >= limit) return true;
                if (!sink.transferOne(filter, into, keepHotbar)) return true;
                moved++;
                cooldown = TRANSFER_INTERVAL_TICKS - 1;
                return false;
            }
        }

        /** Look at the nearest chest or entity; with a duration, keep following it that long. */
        final class AimOp implements Op {
            final String filter;
            final double radius;
            final int follow;
            int ticks;

            AimOp(String filter, double radius, int followTicks) {
                this.filter = filter == null ? "" : filter;
                this.radius = radius;
                this.follow = followTicks;
            }

            public boolean step() {
                ticks++;
                double[] p = target();
                if (p == null) return true;
                boolean aimed = turnToward(p[0], p[1], p[2]);
                if (follow > 0) return ticks >= follow;
                return aimed || ticks > 40;
            }

            double[] target() {
                if (isContainerTarget(filter)) return probe.nearestContainer(radius);
                double[] e = probe.nearestEntity(filter, radius);
                return e == null ? null : new double[]{e[1], e[2], e[3]};
            }
        }

        /**
         * One fair hit: only a mob the player can see within survival reach, turning at a human pace,
         * hitting only when the crosshair really is on it and the attack is fully charged.
         */
        final class AttackOp implements Op {
            final String filter;
            final double reach;
            int ticks;

            AttackOp(String filter, double reach) {
                this.filter = filter == null || filter.isBlank() ? "hostile" : filter;
                this.reach = reach;
            }

            public boolean step() {
                double[] e = probe.nearestMobToHit(filter, reach);
                if (e == null || ++ticks > 40) return true;
                boolean aimed = turnToward(e[1], e[2], e[3]);
                if (probe.crosshairEntityId() == (int) e[0] && probe.attackStrength() >= 0.95f) {
                    tap(sink.actionKey("attack"));
                    return true;
                }
                return false;
            }
        }

        void stopWalking() {
            walkTarget = null;
            sink.walk(false, false, false);
        }

        void tap(String key) {
            press(key, true);
            releaseAfterWait = key;
            waitTicks = 1;
        }

        void applyTurn(double yaw, double pitch) {
            double y = cameraMode.yaw() ? yaw : 0;
            double p = cameraMode.pitch() ? pitch : 0;
            if (y != 0 || p != 0) sink.turn(y, p);
        }
    }

    // ---------------------------------------------------------------- state for HUD/editor

    public boolean isActive() { return active; }
    public boolean isPaused() { return paused; }
    public boolean isCountingDown() { return active && countdown > 0; }
    public int countdownTicks() { return countdown; }
    public long elapsedTicks() { return elapsedTicks; }
    /** 1-based cycle currently running. */
    public int currentCycle() { return cyclesDone + 1; }
    /** 0 = forever. */
    public int totalCycles() { return cyclesTotal; }
    public String scriptName() { return scriptName; }
    public ActionBlock lastExecuted() { return lastExecuted; }
    public int partCount() { return parts.size(); }
    public java.util.Set<String> heldKeys() { return java.util.Collections.unmodifiableSet(held.keySet()); }

    /** Kind of the block most recently executed, for the HUD. */
    public BlockKind lastKind() { return lastExecuted == null ? null : lastExecuted.kind(); }
}
