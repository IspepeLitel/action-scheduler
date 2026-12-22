package com.ispepelitel.actionscheduler.editor;

import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockKind;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Builds the text of a block from a translatable template such as {@code "Hold {key} for {sec} s"}.
 * Placeholders become value "pills"; the rest is plain label text.
 */
public final class BlockLabels {
    /** One piece of a block label. {@code param} names the parameter a pill edits, null for text. */
    public record Segment(String text, String param) {
        public boolean isValue() { return param != null; }
    }

    private static final ThreadLocal<DecimalFormat> NUMBER = ThreadLocal.withInitial(
            () -> new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT)));

    private final Function<String, String> translator;
    private final Function<String, String> keyDisplay;
    private final Function<String, String> buttonDisplay;

    /**
     * @param translator    translation key -> template text (falls back to the key)
     * @param keyDisplay    canonical key name -> readable name
     * @param buttonDisplay LEFT/RIGHT/MIDDLE -> readable name
     */
    public BlockLabels(Function<String, String> translator, Function<String, String> keyDisplay,
                       Function<String, String> buttonDisplay) {
        this.translator = translator;
        this.keyDisplay = keyDisplay;
        this.buttonDisplay = buttonDisplay;
    }

    public List<Segment> segments(ActionBlock block) {
        String template = translator.apply(block.kind().translationKey() + ".label");
        if (template == null || template.isEmpty() || template.equals(block.kind().translationKey() + ".label")) {
            template = fallbackTemplate(block.kind());
        }
        return parse(template, block);
    }

    public String plainText(ActionBlock block) {
        StringBuilder sb = new StringBuilder();
        for (Segment s : segments(block)) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(s.text());
        }
        return sb.toString();
    }

    List<Segment> parse(String template, ActionBlock block) {
        List<Segment> out = new ArrayList<>();
        int i = 0;
        while (i < template.length()) {
            int open = template.indexOf('{', i);
            if (open < 0) {
                addText(out, template.substring(i));
                break;
            }
            int close = template.indexOf('}', open);
            if (close < 0) {
                addText(out, template.substring(i));
                break;
            }
            addText(out, template.substring(i, open));
            String param = template.substring(open + 1, close);
            out.add(new Segment(valueText(param, block), param));
            i = close + 1;
        }
        return out;
    }

    private static void addText(List<Segment> out, String text) {
        String t = text.strip();
        if (!t.isEmpty()) out.add(new Segment(t, null));
    }

    private String valueText(String param, ActionBlock b) {
        return switch (param) {
            case "key" -> keyDisplay.apply(b.value());
            case "button" -> buttonDisplay.apply(b.value());
            case "sec", "yaw", "x", "n" -> number(b.number());
            case "pitch", "y", "n2" -> number(b.number2());
            case "text" -> textValue(b);
            case "a", "b" -> "_";
            case "z" -> number(b.number3());
            case "cond" -> conditionText(b);
            case "dur" -> number(b.duration());
            case "times" -> Integer.toString(b.repeatCount());
            default -> "?";
        };
    }

    /** "health < 10", "holding pickaxe", "key Shift down"... */
    public String conditionText(ActionBlock b) {
        com.ispepelitel.actionscheduler.model.Condition c = b.condition();
        if (c == null) return "?";
        String name = translator.apply(c.translationKey());
        if (name == null || name.equals(c.translationKey())) name = c.id().replace('_', ' ');
        return switch (c.param()) {
            case NONE -> name;
            case NUMBER -> name + " " + number(b.number());
            case TEXT -> name + " " + (b.value() == null || b.value().isBlank() ? "*" : b.value());
            case KEY -> name + " " + keyDisplay.apply(b.value());
        };
    }

    public static String number(double v) {
        if (v == 0) return "0";
        return NUMBER.get().format(v);
    }

    static String fallbackTemplate(BlockKind kind) {
        return switch (kind) {
            case EVENT_START -> "When started";
            case WAIT -> "Wait {sec} s";
            case KEY_TAP -> "Tap {key}";
            case KEY_HOLD -> "Hold {key} for {sec} s";
            case KEY_PRESS -> "Press {key}";
            case KEY_RELEASE -> "Release {key}";
            case CAMERA_TURN -> "Turn camera \u2194 {yaw}\u00b0 \u2195 {pitch}\u00b0 in {dur} s";
            case CAMERA_LOOK -> "Look at \u2194 {yaw}\u00b0 \u2195 {pitch}\u00b0";
            case MOUSE_CLICK -> "Click {button}";
            case REPEAT -> "Repeat {times} times";
            case REPEAT_FOREVER -> "Repeat forever";
            case STOP -> "Stop script";
            case WHEN_KEY -> "When {key} pressed";
            case WHEN_PLAYER_NEAR -> "When a player is within {n} blocks";
            case WHEN_HEALTH_BELOW -> "When health drops below {n}";
            case CAMERA_LOOK_AT -> "Look at X {x} Y {y} Z {z} in {dur} s";
            case WAIT_UNTIL -> "Wait until {a}";
            case IF -> "If {a} then";
            case IF_ELSE -> "If {a} then";
            case REPEAT_UNTIL -> "Repeat until {a}";
            case WAIT_RANDOM -> "Wait random {n} to {n2} s";
            case SELECT_SLOT -> "Select slot {n}";
            case TAKE_ITEM -> "Take {text} to slot {n}";
            case SAY -> "Say {text} for {n} s";
            case BROADCAST -> "Broadcast {text}";
            case WHEN_RECEIVE -> "When I receive {text}";
            case WHEN_CHAT -> "When chat says {text}";
            case SEND_CHAT -> "Send to chat {text}";
            case GO_TO -> "Walk to X {x} Y {y} Z {z}";
            case COND_ON_GROUND -> "on ground";
            case COND_IN_WATER -> "in water";
            case COND_SNEAKING -> "sneaking";
            case COND_HEALTH_BELOW -> "health < {n}";
            case COND_FOOD_BELOW -> "food < {n}";
            case COND_HOLDING -> "holding {text}";
            case COND_HAS_ITEM -> "has {text}";
            case COND_LOOKING_AT -> "looking at {text}";
            case COND_PLAYER_NEAR -> "player within {n}";
            case COND_KEY_DOWN -> "{key} down";
            case COND_CHANCE -> "chance {n}%";
            case AND -> "{a} and {b}";
            case OR -> "{a} or {b}";
            case NOT -> "not {a}";
            case WHEN_INVENTORY_FULL -> "When inventory is full";
            case COND_INVENTORY_FULL -> "inventory full";
            case COND_FREE_SLOTS_BELOW -> "free slots < {n}";
            case COND_CONTAINER_OPEN -> "chest open";
            case COND_MOB_NEAR -> "{text} within {n}";
            case OPEN_CONTAINER -> "Open nearest chest";
            case DEPOSIT_ITEMS -> "Put {text} into chest";
            case WITHDRAW_ITEMS -> "Take {text} from chest";
            case CLOSE_CONTAINER -> "Close chest";
            case LOOK_AT_NEAREST -> "Look at nearest {text}";
            case ATTACK_NEAREST -> "Hit nearest {text}";
            case EQUIP_OFFHAND -> "Put {text} into offhand";
            case COND_OFFHAND -> "offhand: {text}";
        };
    }

    /** Text values: item / block ids are shown without "minecraft:", an empty item filter means "all". */
    private String textValue(ActionBlock b) {
        String v = b.value();
        if (v == null || v.isBlank()) {
            return switch (b.kind()) {
                case WHEN_CHAT -> "*";
                case DEPOSIT_ITEMS, WITHDRAW_ITEMS -> translator.apply("label.action_scheduler.all_items");
                default -> "?";
            };
        }
        if (v.startsWith("#minecraft:")) return "#" + v.substring(11);
        if (v.startsWith("minecraft:")) return v.substring(10);
        String mob = mobFilterLabel(v);
        if (mob != null && (b.kind() == BlockKind.ATTACK_NEAREST || b.kind() == BlockKind.LOOK_AT_NEAREST
                || b.kind() == BlockKind.COND_MOB_NEAR)) return mob;
        return v;
    }

    private String mobFilterLabel(String v) {
        String k = switch (v.strip().toLowerCase(java.util.Locale.ROOT)) {
            case "hostile" -> "label.action_scheduler.filter.hostile";
            case "animal" -> "label.action_scheduler.filter.animal";
            case "player" -> "label.action_scheduler.filter.player";
            case "any" -> "label.action_scheduler.filter.any";
            case "chest", "container" -> "label.action_scheduler.filter.chest";
            default -> null;
        };
        if (k == null) return null;
        String t = translator.apply(k);
        return t.equals(k) ? v : t;
    }
}
