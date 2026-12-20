package com.suebern.kinemote.emote;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class EmoteData {
    public final String id;
    public final String name;
    public final String author;
    public final String description;
    public final int beginTick;
    public final int endTick;
    public final int stopTick;
    public final boolean isInfinite;
    public final int returnToTick;
    public final boolean isEasingBefore;
    final Map<String, Part> parts;

    private EmoteData(String id, String name, String author, String description, int beginTick, int endTick, int stopTick,
                      boolean isInfinite, int returnToTick, boolean isEasingBefore, Map<String, Part> parts) {
        this.id = id;
        this.name = name;
        this.author = author;
        this.description = description;
        this.beginTick = beginTick;
        this.endTick = endTick;
        this.stopTick = stopTick;
        this.isInfinite = isInfinite;
        this.returnToTick = returnToTick;
        this.isEasingBefore = isEasingBefore;
        this.parts = parts;
    }

    public @Nullable Part part(@NotNull String name) {
        var p = parts.get(name);
        return p != null && p.isEnabled() ? p : null;
    }

    record Key(int tick, float value, EmoteEase ease, Float easingArg) {
        Key(int tick, float value) {
            this(tick, value, EmoteEase.INOUTSINE, null);
        }
    }

    static final class Axis {
        final float defaultValue;
        final boolean isAngle;
        final List<Key> keys = new ArrayList<>();
        boolean enabled;

        Axis(float defaultValue, boolean isAngle) {
            this.defaultValue = defaultValue;
            this.isAngle = isAngle;
        }

        int length() {
            return keys.size();
        }

        int findAtTick(int tick) {
            int i = Collections.binarySearch(keys, null, (frame, ignore) -> Integer.compare(frame.tick, tick));
            if (i < 0) i = -i - 2;
            if (i + 1 < keys.size() && keys.get(i + 1).tick == tick) return i + 1;
            return i;
        }

        void add(int tick, float value, EmoteEase ease, int rotate, boolean degrees, Float arg) {
            if (degrees && isAngle) value *= 0.01745329251f;
            add(new Key(tick, value, ease, arg));
            if (isAngle && rotate != 0) add(new Key(tick, (float) (value + Math.PI * 2d * rotate), ease, arg));
        }

        private void add(Key key) {
            enabled = true;
            keys.add(findAtTick(key.tick) + 1, key);
        }

        void optimize(boolean isLooped, int returnToTick) {
            for (int i = 1; i < keys.size() - 1; i++) {
                if (keys.get(i - 1).value != keys.get(i).value) continue;
                if (keys.size() <= i + 1 || keys.get(i).value != keys.get(i + 1).value) continue;
                if (isLooped && keys.get(i - 1).tick < returnToTick && keys.get(i).tick >= returnToTick) continue;
                keys.remove(i--);
            }
        }
    }

    public static final class Part {
        final Axis x, y, z, pitch, yaw, roll, scaleX, scaleY, scaleZ, bend, bendDirection;

        Part(float x, float y, float z) {
            this.x = new Axis(x, false);
            this.y = new Axis(y, false);
            this.z = new Axis(z, false);
            this.pitch = new Axis(0, true);
            this.yaw = new Axis(0, true);
            this.roll = new Axis(0, true);
            this.scaleX = new Axis(1, false);
            this.scaleY = new Axis(1, false);
            this.scaleZ = new Axis(1, false);
            this.bend = new Axis(0, true);
            this.bendDirection = new Axis(0, true);
        }

        public boolean isEnabled() {
            return x.enabled || y.enabled || z.enabled || pitch.enabled || yaw.enabled || roll.enabled
                || bend.enabled || bendDirection.enabled || scaleX.enabled || scaleY.enabled || scaleZ.enabled;
        }

        void optimize(boolean looped, int ret) {
            for (var a : List.of(x, y, z, pitch, yaw, roll, bend, bendDirection, scaleX, scaleY, scaleZ)) a.optimize(looped, ret);
        }
    }

    public static @NotNull EmoteData read(@NotNull String id, @NotNull JsonObject node) throws JsonParseException {
        if (!node.has("emote")) throw new JsonParseException("not an Emotecraft emote (missing \"emote\")");
        int version = node.has("version") ? node.get("version").getAsInt() : 1;
        var e = node.getAsJsonObject("emote");
        int beginTick = e.has("beginTick") ? e.get("beginTick").getAsInt() : 0;
        int endTick = e.get("endTick").getAsInt();
        if (endTick <= 0) throw new JsonParseException("endTick must be greater than 0");
        boolean looped = false;
        int returnTick = 0;
        if (e.has("isLoop") && e.has("returnTick")) {
            looped = e.get("isLoop").getAsBoolean();
            returnTick = e.get("returnTick").getAsInt();
            if (looped && (returnTick > endTick || returnTick < 0))
                throw new JsonParseException("returnTick must be between 0 and endTick");
        }
        int stopTick = e.has("stopTick") ? e.get("stopTick").getAsInt() : endTick;
        boolean degrees = !e.has("degrees") || e.get("degrees").getAsBoolean();
        boolean easingBefore = e.has("easeBeforeKeyframe") && e.get("easeBeforeKeyframe").getAsBoolean();

        var parts = new HashMap<String, Part>();
        parts.put("head", new Part(0, 0, 0));
        parts.put("body", new Part(0, 0, 0));
        parts.put("rightArm", new Part(-5, 2, 0));
        parts.put("leftArm", new Part(5, 2, 0));
        parts.put("leftLeg", new Part(1.9f, 12, 0.1f));
        parts.put("rightLeg", new Part(-1.9f, 12, 0.1f));
        parts.put("leftItem", new Part(0, 0, 0));
        parts.put("rightItem", new Part(0, 0, 0));
        parts.put("torso", new Part(0, 0, 0));

        for (JsonElement n : e.getAsJsonArray("moves")) {
            var obj = n.getAsJsonObject();
            int tick = obj.get("tick").getAsInt();
            var ease = EmoteEase.fromString(obj.has("easing") ? obj.get("easing").getAsString() : "linear");
            Float easingArg = null;
            if (obj.has("easingArg") && obj.get("easingArg").isJsonPrimitive()) easingArg = obj.get("easingArg").getAsFloat();
            int turn = obj.has("turn") ? obj.get("turn").getAsInt() : 0;
            for (var entry : obj.entrySet()) {
                var key = entry.getKey();
                if (key.equals("tick") || key.equals("comment") || key.equals("easing") || key.equals("turn")) continue;
                if (!entry.getValue().isJsonObject()) continue;
                if (version < 3 && key.equals("torso")) key = "body";
                var part = parts.computeIfAbsent(key, k -> new Part(0, 0, 0));
                var pn = entry.getValue().getAsJsonObject();
                add(part.x, "x", pn, degrees, tick, ease, easingArg, turn);
                add(part.y, "y", pn, degrees, tick, ease, easingArg, turn);
                add(part.z, "z", pn, degrees, tick, ease, easingArg, turn);
                add(part.pitch, "pitch", pn, degrees, tick, ease, easingArg, turn);
                add(part.yaw, "yaw", pn, degrees, tick, ease, easingArg, turn);
                add(part.roll, "roll", pn, degrees, tick, ease, easingArg, turn);
                add(part.scaleX, "scaleX", pn, degrees, tick, ease, easingArg, turn);
                add(part.scaleY, "scaleY", pn, degrees, tick, ease, easingArg, turn);
                add(part.scaleZ, "scaleZ", pn, degrees, tick, ease, easingArg, turn);
                add(part.bend, "bend", pn, degrees, tick, ease, easingArg, turn);
                add(part.bendDirection, "axis", pn, degrees, tick, ease, easingArg, turn);
            }
        }
        for (var p : parts.values()) p.optimize(looped, returnTick);

        beginTick = Math.max(beginTick, 0);
        int fixedEnd = Math.max(beginTick + 1, endTick);
        stopTick = stopTick <= fixedEnd ? fixedEnd + 3 : stopTick;
        endTick = fixedEnd;
        return new EmoteData(
            id,
            text(node.get("name"), id),
            text(node.get("author"), ""),
            text(node.get("description"), ""),
            beginTick, endTick, stopTick, looped, returnTick, easingBefore, parts
        );
    }

    private static void add(Axis axis, String name, JsonObject node, boolean degrees, int tick, EmoteEase ease, Float arg, int turn) {
        if (node.has(name)) axis.add(tick, node.get(name).getAsFloat(), ease, turn, degrees, arg);
    }

    private static String text(@Nullable JsonElement element, String fallback) {
        if (element == null || element.isJsonNull()) return fallback;
        if (element.isJsonPrimitive()) return element.getAsString();
        if (element.isJsonObject()) {
            var o = element.getAsJsonObject();
            for (var k : new String[] { "text", "fallback", "translate" }) {
                if (o.has(k) && o.get(k).isJsonPrimitive()) return o.get(k).getAsString();
            }
        }
        return fallback;
    }

    float value(@NotNull Axis axis, int currentTick, boolean isLoopStarted, float currentValue) {
        if (!axis.enabled) return currentValue;
        int pos = axis.findAtTick(currentTick);
        Key before = findBefore(axis, pos, currentValue, currentTick);
        if (isLoopStarted && before.tick < returnToTick) {
            before = findBefore(axis, axis.findAtTick(endTick), currentValue, currentTick);
        }
        Key after = findAfter(axis, pos, currentValue, currentTick);
        if (isInfinite && after.tick > endTick) {
            after = findAfter(axis, axis.findAtTick(returnToTick - 1), currentValue, currentTick);
        }
        return valueFromKeyframes(before, after, currentTick);
    }

    private Key findBefore(Axis axis, int pos, float currentState, int currentTick) {
        if (pos == -1) {
            return currentTick < beginTick
                ? new Key(0, currentState)
                : currentTick < endTick
                    ? new Key(beginTick, axis.defaultValue)
                    : new Key(endTick, axis.defaultValue);
        }
        var frame = axis.keys.get(pos);
        if (!isInfinite && currentTick >= endTick && pos == axis.length() - 1 && frame.tick < endTick) {
            return new Key(endTick, frame.value, frame.ease, frame.easingArg);
        }
        return frame;
    }

    private Key findAfter(Axis axis, int pos, float currentState, int currentTick) {
        if (axis.length() > pos + 1) return axis.keys.get(pos + 1);
        if (isInfinite) return new Key(endTick + 1, axis.defaultValue);
        if (currentTick < endTick && axis.length() > 0) {
            var last = axis.keys.get(axis.length() - 1);
            return new Key(endTick, last.value, last.ease, last.easingArg);
        }
        return currentTick >= endTick
            ? new Key(stopTick, currentState)
            : currentTick >= beginTick
                ? new Key(endTick, axis.defaultValue)
                : new Key(beginTick, axis.defaultValue);
    }

    private float valueFromKeyframes(Key before, Key after, int currentTick) {
        int tickBefore = before.tick;
        int tickAfter = after.tick;
        if (tickBefore >= tickAfter) {
            if (currentTick < tickBefore) tickBefore -= endTick - returnToTick + 1;
            else tickAfter += endTick - returnToTick + 1;
        }
        if (tickBefore == tickAfter) return before.value;
        float f = (currentTick - (float) tickBefore) / (tickAfter - tickBefore);
        var easeFrom = isEasingBefore ? after : before;
        return before.value + easeFrom.ease.invoke(f, easeFrom.easingArg) * (after.value - before.value);
    }
}
