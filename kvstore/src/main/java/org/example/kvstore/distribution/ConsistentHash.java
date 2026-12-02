package org.example.kvstore.distribution;

import org.jgroups.Address;
import org.jgroups.View;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;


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
            pos = ring.first();
        }
        return addresses.get(pos);
    }

    private static int spread(int h) {
        h ^= (h >>> 16);
        h *= 0x85ebca6b;
        h ^= (h >>> 13);
        h *= 0xc2b2ae35;
        h ^= (h >>> 16);
        return h;
    }

}
