package org.example.kvstore.distribution;

import org.jgroups.Address;
import org.jgroups.View;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * Consistent hashing over a ring of 2^32 positions.
 * Each node sits at the position given by the hash code of its (UUID) address.
 * A key is stored by the first node found clockwise from the key's position.
 */
public class ConsistentHash implements Strategy{

    private TreeSet<Integer> ring;
    private Map<Integer,Address> addresses;

    public ConsistentHash(View view){
        this.ring = new TreeSet<>();
        this.addresses = new HashMap<>();
        for (Address addr : view.getMembers()) {
            int pos = addr.hashCode();
            ring.add(pos);
            addresses.put(pos, addr);
        }
    }

    @Override
    public Address lookup(Object key){
        if (ring.isEmpty()) {
            return null;
        }
        Integer pos = ring.ceiling(spread(key.hashCode()));
        if (pos == null) {
            pos = ring.first(); // wrap around the ring
        }
        return addresses.get(pos);
    }

    // Small keys (e.g., integers) would otherwise all land on the same arc of the ring.
    private static int spread(int h) {
        h ^= (h >>> 16);
        h *= 0x85ebca6b;
        h ^= (h >>> 13);
        h *= 0xc2b2ae35;
        h ^= (h >>> 16);
        return h;
    }

}
