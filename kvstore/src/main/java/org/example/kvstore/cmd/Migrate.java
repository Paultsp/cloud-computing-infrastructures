package org.example.kvstore.cmd;

import java.util.Map;

/**
 * Carries a batch of key/value pairs that the receiver must now store.
 * Used to migrate data when the view changes. It is not acknowledged.
 */
public class Migrate<K,V> extends Command<K,V> {

    private final Map<K,V> entries;

    public Migrate(Map<K,V> entries){
        super(null, null);
        this.entries = entries;
    }

    public Map<K,V> getEntries(){
        return entries;
    }

    @Override
    public String toString() {
        return "Migrate{"+entries.size()+" entries}";
    }

}
