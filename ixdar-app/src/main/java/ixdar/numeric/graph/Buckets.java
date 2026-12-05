package ixdar.numeric.graph;

import java.util.Arrays;

/**
 * Counting sort of items by an integer key: the start offset of each key's bucket, then the items filed bucket by bucket in
 * ascending item order.
 */
public final class Buckets {
    private Buckets() {
    }

    /**
     * Start offsets of the buckets of a key per item.
     *
     * @param keys key of each item, each below keyCount
     * @param itemCount how many leading entries of keys are items
     * @param keyCount number of distinct keys, buckets 0 to keyCount - 1
     * @return keyCount + 1 offsets; bucket k spans [offsets[k], offsets[k + 1])
     */
    public static int[] starts(int[] keys, int itemCount, int keyCount) {
        int[] starts = new int[keyCount + 1];
        for (int item = 0; item < itemCount; item++) {
            starts[keys[item] + 1]++;
        }
        for (int key = 0; key < keyCount; key++) {
            starts[key + 1] += starts[key];
        }
        return starts;
    }

    /**
     * Files every item into its key's bucket.
     *
     * @param keys key of each item
     * @param itemCount how many leading entries of keys are items
     * @param starts offsets from {@link #starts}
     * @return the item indices, bucket by bucket, ascending within a bucket
     */
    public static int[] items(int[] keys, int itemCount, int[] starts) {
        int[] filed = new int[itemCount];
        int[] cursor = Arrays.copyOf(starts, starts.length - 1);
        for (int item = 0; item < itemCount; item++) {
            filed[cursor[keys[item]]++] = item;
        }
        return filed;
    }
}
