package edu.yildiz.ecommerce.segmentation.algorithm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The silhouette score of a clustering: for every point, how much closer it is to its own cluster than to the
 * nearest other cluster. It runs from -1 (probably in the wrong cluster) to 1 (clearly separated); about 0 means the
 * clusters overlap. Comparing every point with every other point is quadratic, so a large data set is measured on
 * a random sample of fixed size and fixed seed.
 */
public final class Silhouette {

    public static final int DEFAULT_SAMPLE_SIZE = 3000;
    public static final long DEFAULT_SEED = 42L;

    private Silhouette() {
    }

    public static double score(double[][] points, int[] assignments, int clusters) {
        return score(points, assignments, clusters, DEFAULT_SAMPLE_SIZE, DEFAULT_SEED);
    }

    public static double score(double[][] points, int[] assignments, int clusters, int sampleSize, long seed) {
        if (clusters < 2 || points.length < 2) {
            return 0;
        }
        List<Integer> indexes = new ArrayList<>(points.length);
        for (int i = 0; i < points.length; i++) {
            indexes.add(i);
        }
        if (points.length > sampleSize) {
            Collections.shuffle(indexes, new Random(seed));
            indexes = indexes.subList(0, sampleSize);
        }
        double total = 0;
        for (int i : indexes) {
            total += pointScore(i, points, assignments, clusters, indexes);
        }
        return total / indexes.size();
    }

    private static double pointScore(int point, double[][] points, int[] assignments, int clusters,
                                     List<Integer> sample) {
        double[] distanceSums = new double[clusters];
        int[] counts = new int[clusters];
        for (int other : sample) {
            if (other == point) {
                continue;
            }
            distanceSums[assignments[other]] += distance(points[point], points[other]);
            counts[assignments[other]]++;
        }
        int own = assignments[point];
        if (counts[own] == 0) {
            return 0;
        }
        double inside = distanceSums[own] / counts[own];
        double nearestOther = Double.MAX_VALUE;
        for (int cluster = 0; cluster < clusters; cluster++) {
            if (cluster != own && counts[cluster] > 0) {
                nearestOther = Math.min(nearestOther, distanceSums[cluster] / counts[cluster]);
            }
        }
        if (nearestOther == Double.MAX_VALUE) {
            return 0;
        }
        double largest = Math.max(inside, nearestOther);
        return largest == 0 ? 0 : (nearestOther - inside) / largest;
    }

    private static double distance(double[] a, double[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            double difference = a[i] - b[i];
            sum += difference * difference;
        }
        return Math.sqrt(sum);
    }
}
