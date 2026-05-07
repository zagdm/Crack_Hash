package org.crackHash.worker.util;

import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

import org.paukov.combinatorics3.Generator;

public class PermutationsParted implements Iterable<String>{
    public final long count;
    private final long start;
    private final Stream<List<String>> permutationStream;

    public PermutationsParted(List<String> alphabet, int maxLength, long skip, long count) {
        Stream<List<String>> acc = Stream.empty();
        for (int i = 1; i <= maxLength; i++) {
            acc = Stream.concat(acc, Generator.permutation(alphabet).withRepetitions(i).stream());
        }
        this.permutationStream = acc;
        this.count = count;
        this.start = skip;
    }

    @Override
    public Iterator<String> iterator() {
        return permutationStream.skip(start).limit(count).map(x -> String.join("", x)).iterator();
    }

    public static PermutationsParted getCandidates(List<String> alphabet, int maxLength, int partCount, int partNumber) {
        long alphabetSize = alphabet.size();
        long total = 0;
        for (int len = 1; len <= maxLength; len++) {
            total += (long)Math.pow(alphabetSize, len);
        }
        long partSize = total / partCount;
        long skip = ((long) partNumber) * partSize;
        long count = (partNumber == partCount - 1) ? total - skip : partSize;
        return new PermutationsParted(alphabet, maxLength, skip, count);
    }
}