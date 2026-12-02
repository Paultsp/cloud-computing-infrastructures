package org.example.kvstore.distribution;

import org.jgroups.Address;
import org.jgroups.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Naive strategy: the owner of a key is the (hash mod n)-th member of the view.
 * Adding a node changes n, hence moves most of the keys.
 */
public class RoundRobin implements Strategy{

    private final List<Address> addresses;

    public RoundRobin(View view){
        this.addresses = new ArrayList<>(view.getMembers());
    }

    @Override
    public Address lookup(Object key){
        if (addresses.isEmpty()) {
            return null;
        }
        return addresses.get(Math.floorMod(key.hashCode(), addresses.size()));
    }

}
