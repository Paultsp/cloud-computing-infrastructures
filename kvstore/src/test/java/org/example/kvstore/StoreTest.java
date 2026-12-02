package org.example.kvstore;

import org.example.kvstore.distribution.ConsistentHash;
import org.example.kvstore.distribution.RoundRobin;
import org.example.kvstore.distribution.Strategy;
import org.jgroups.Address;
import org.jgroups.View;
import org.jgroups.util.UUID;
import org.junit.Assert;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

public class StoreTest {

    @Test
    public void baseOperations() {
        StoreManager manager = new StoreManager();
        Store<Integer, Integer> store = manager.newStore();

        assert store.get(1) == null;

        store.put(42, 1);
        assert store.get(42).equals(1);

        assert store.put(42, 2).equals(1);

        manager.stop();
	
    }

    @Test
    public void multipleStores(){
        int NCALLS = 1000;
        Random rand = new Random(System.nanoTime());

        StoreManager manager = new StoreManager();
        Store<Integer, Integer> store1 = manager.newStore("store1");
        Store<Integer, Integer> store2 = manager.newStore("store2");
        Store<Integer, Integer> store3 = manager.newStore("store3");

        for (int i=0; i<NCALLS; i++) {
            int k = rand.nextInt();
            int v = rand.nextInt();
            store1.put(k, v);
            assert rand.nextBoolean() ? store2.get(k).equals(v) : store3.get(k).equals(v);
        }

	manager.stop();
    }


    @Test
    public void dataMigration() throws Exception {
        int N = 1000;
        Random rand = new Random(42);
        Map<Integer,Integer> expected = new HashMap<>();

        StoreManager manager = new StoreManager();
        StoreImpl<Integer, Integer> s1 = (StoreImpl<Integer, Integer>) manager.newStore("store1");
        StoreImpl<Integer, Integer> s2 = (StoreImpl<Integer, Integer>) manager.newStore("store2");
        StoreImpl<Integer, Integer> s3 = (StoreImpl<Integer, Integer>) manager.newStore("store3");
        waitUntil(() -> true, 500); // let the 3-node view settle everywhere

        while (expected.size() < N) {
            int k = rand.nextInt();
            expected.put(k, k + 1);
            s1.put(k, k + 1);
        }
        Assert.assertEquals(N, s1.localSize() + s2.localSize() + s3.localSize());

        // A new node joins: the existing nodes hand over the keys it is now in charge of.
        StoreImpl<Integer, Integer> s4 = (StoreImpl<Integer, Integer>) manager.newStore("store4");
        boolean migrated = waitUntil(() ->
                s4.localSize() > 0
                && s1.localSize() + s2.localSize() + s3.localSize() + s4.localSize() == N
                && expected.entrySet().stream().allMatch(e -> e.getValue().equals(s1.get(e.getKey()))), 10000);

        Assert.assertTrue("data not migrated in time", migrated);
        for (Map.Entry<Integer,Integer> e : expected.entrySet()) {
            Assert.assertEquals(e.getValue(), s4.get(e.getKey()));
        }

        manager.stop();
    }

    @Test
    public void strategyComparison() {
        int NODES = 10;
        int NKEYS = 10000;
        Random rand = new Random(42);

        Address[] before = new Address[NODES];
        for (int i = 0; i < NODES; i++) before[i] = UUID.randomUUID();
        Address[] after = java.util.Arrays.copyOf(before, NODES + 1);
        after[NODES] = UUID.randomUUID();
        View viewBefore = View.create(before[0], 1, before);
        View viewAfter = View.create(after[0], 2, after);

        int[] keys = new int[NKEYS];
        for (int i = 0; i < NKEYS; i++) keys[i] = rand.nextInt();

        int movedConsistent = moved(new ConsistentHash(viewBefore), new ConsistentHash(viewAfter), keys);
        int movedRoundRobin = moved(new RoundRobin(viewBefore), new RoundRobin(viewAfter), keys);

        System.out.printf("Adding 1 node to %d: consistent hashing moved %d/%d pairs, round-robin moved %d/%d%n",
                NODES, movedConsistent, NKEYS, movedRoundRobin, NKEYS);
        Assert.assertTrue(movedConsistent < movedRoundRobin);

        // With consistent hashing, pairs only ever move to the new node.
        Strategy c1 = new ConsistentHash(viewBefore);
        Strategy c2 = new ConsistentHash(viewAfter);
        for (int k : keys) {
            if (!c1.lookup(k).equals(c2.lookup(k))) {
                Assert.assertEquals(after[NODES], c2.lookup(k));
            }
        }
    }

    private static int moved(Strategy before, Strategy after, int[] keys) {
        int n = 0;
        for (int k : keys) {
            if (!before.lookup(k).equals(after.lookup(k))) n++;
        }
        return n;
    }

    private static boolean waitUntil(java.util.function.BooleanSupplier cond, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (cond.getAsBoolean()) return true;
            Thread.sleep(50);
        }
        return cond.getAsBoolean();
    }

}
