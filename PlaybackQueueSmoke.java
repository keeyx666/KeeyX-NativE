import com.x.keeyx.core.PlaybackQueue;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

public final class PlaybackQueueSmoke {
    public static void main(String[] args) {
        List<String> queue = Arrays.asList("a", "b", "c");
        Set<String> played = new HashSet<>();
        if (PlaybackQueue.nextIndex(queue, "a", false, false, played, new Random(1)) != 1)
            throw new AssertionError("sequential next failed");
        if (PlaybackQueue.nextIndex(queue, "c", false, false, played, new Random(1)) != -1)
            throw new AssertionError("sequential end should stop without repeat");
        if (PlaybackQueue.nextIndex(queue, "c", false, true, played, new Random(1)) != 0)
            throw new AssertionError("sequential repeat should wrap");

        played.clear();
        played.add("a");
        int shuffled = PlaybackQueue.nextIndex(queue, "a", true, false, played, new Random(7));
        if (shuffled < 1 || shuffled > 2) throw new AssertionError("shuffle should choose an unplayed item");
        played.add("b"); played.add("c");
        if (PlaybackQueue.nextIndex(queue, "c", true, false, played, new Random(1)) != -1)
            throw new AssertionError("shuffle should stop after all items without repeat");
        int repeatedShuffle = PlaybackQueue.nextIndex(queue, "c", true, true, played, new Random(1));
        if (repeatedShuffle < 0 || repeatedShuffle > 1)
            throw new AssertionError("shuffle repeat should restart without immediately repeating current");

        List<String> single = Arrays.asList("only");
        played.clear();
        if (PlaybackQueue.nextIndex(single, "only", true, false, played, new Random(1)) != 0)
            throw new AssertionError("unplayed single item should play once");
        played.add("only");
        if (PlaybackQueue.nextIndex(single, "only", true, false, played, new Random(1)) != -1)
            throw new AssertionError("single shuffle item should stop without repeat");
        if (PlaybackQueue.nextIndex(single, "only", true, true, played, new Random(1)) != 0)
            throw new AssertionError("single shuffle item should repeat when enabled");
        if (PlaybackQueue.nextIndex(java.util.Collections.emptyList(), "x", false, true, played, new Random(1)) != -1)
            throw new AssertionError("empty queue should stop");
        System.out.println("PlaybackQueue smoke test: PASS");
    }
}
