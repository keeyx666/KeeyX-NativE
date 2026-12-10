package com.x.keeyx.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Pure queue progression logic shared by foreground UI and background playback service. */
public final class PlaybackQueue {
    private PlaybackQueue() {}

    public static int nextIndex(List<String> keys, String currentKey, boolean shuffle,
                                boolean repeat, Set<String> playedKeys, Random random) {
        if (keys == null || keys.isEmpty()) return -1;
        int current = currentKey == null ? -1 : keys.indexOf(currentKey);
        if (!shuffle) {
            if (current + 1 < keys.size()) return current + 1;
            return repeat ? 0 : -1;
        }
        ArrayList<Integer> candidates = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            if (playedKeys == null || !playedKeys.contains(keys.get(i))) candidates.add(i);
        }
        if (candidates.isEmpty() && repeat) {
            if (playedKeys != null) playedKeys.clear();
            for (int i = 0; i < keys.size(); i++) candidates.add(i);
            if (current >= 0 && candidates.size() > 1) candidates.remove(Integer.valueOf(current));
        }
        if (candidates.isEmpty()) return -1;
        Random source = random == null ? new Random() : random;
        return candidates.get(source.nextInt(candidates.size()));
    }
}
