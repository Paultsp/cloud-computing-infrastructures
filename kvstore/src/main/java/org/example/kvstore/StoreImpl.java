package org.example.kvstore;

import org.example.kvstore.cmd.Command;
import org.example.kvstore.cmd.CommandFactory;
import org.example.kvstore.cmd.Get;
import org.example.kvstore.cmd.Migrate;
import org.example.kvstore.cmd.Put;
import org.example.kvstore.cmd.Reply;
import org.example.kvstore.distribution.ConsistentHash;
import org.example.kvstore.distribution.Strategy;
import org.jgroups.Address;
import org.jgroups.JChannel;
import org.jgroups.Message;
import org.jgroups.ReceiverAdapter;
import org.jgroups.View;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class StoreImpl<K,V> extends ReceiverAdapter implements Store<K,V>{

    // All stores join the same cluster, whatever their name.
    private static final String CLUSTER = "kvstore";

    private String name;
    private volatile Strategy strategy;
    private Map<K,V> data;
    private CommandFactory<K,V> factory;

    private JChannel channel;
    private ExecutorService workers;
    private volatile CompletableFuture<V> pending;

    public StoreImpl(String name) {
        this.name = name;
    }

    @Override
    public void open() throws Exception{
        data = new ConcurrentHashMap<>();
        factory = new CommandFactory<>();
        workers = Executors.newCachedThreadPool();
        channel = new JChannel();
        channel.setReceiver(this);
        channel.connect(CLUSTER);
        if (strategy == null) {
            strategy = new ConsistentHash(channel.getView());
        }
    }

    @Override
    public void viewAccepted(View view) {
        Strategy previous = strategy;
        Strategy next = new ConsistentHash(view);
        strategy = next;
        if (previous != null) {
            migrate(next);
        }
    }

    /**
     * Pushes to their new owner the pairs this node is no longer in charge of.
     * Client accesses are assumed to be stopped during the migration.
     */
    private void migrate(Strategy next) {
        Address self = channel.getAddress();
        Map<Address,Map<K,V>> outgoing = new HashMap<>();
        for (Map.Entry<K,V> e : data.entrySet()) {
            Address owner = next.lookup(e.getKey());
            if (!owner.equals(self)) {
                outgoing.computeIfAbsent(owner, a -> new HashMap<>()).put(e.getKey(), e.getValue());
            }
        }
        for (Map.Entry<Address,Map<K,V>> batch : outgoing.entrySet()) {
            send(batch.getKey(), factory.newMigrateCmd(batch.getValue()));
            data.keySet().removeAll(batch.getValue().keySet());
        }
    }

    /** Number of pairs stored at this node. */
    public int localSize() {
        return data.size();
    }

    @Override
    public void receive(Message msg) {
        Command<K,V> cmd = (Command<K,V>) msg.getObject();
        workers.submit(new CmdHandler(msg.getSrc(), cmd));
    }

    @Override
    public V get(K k) {
        return execute(factory.newGetCmd(k));
    }

    @Override
    public V put(K k, V v) {
        return execute(factory.newPutCmd(k, v));
    }

    /**
     * Executes a command locally if this node is in charge of the key,
     * otherwise forwards it to the owner and waits for its reply.
     */
    private synchronized V execute(Command<K,V> cmd) {
        Address dst = strategy.lookup(cmd.getKey());
        if (dst.equals(channel.getAddress())) {
            return executeLocal(cmd);
        }
        CompletableFuture<V> future = new CompletableFuture<>();
        pending = future;
        send(dst, cmd);
        try {
            return future.get();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private V executeLocal(Command<K,V> cmd) {
        if (cmd instanceof Get) {
            return data.get(cmd.getKey());
        }
        if (cmd instanceof Put) {
            return data.put(cmd.getKey(), cmd.getValue());
        }
        throw new IllegalArgumentException("Unknown command " + cmd);
    }

    void send(Address dst, Command<K,V> command) {
        try {
            channel.send(new Message(dst, command));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private class CmdHandler implements Callable<Void> {

        private final Address caller;
        private final Command<K,V> command;

        CmdHandler(Address caller, Command<K,V> command) {
            this.caller = caller;
            this.command = command;
        }

        @Override
        public Void call() {
            if (command instanceof Migrate) {
                data.putAll(((Migrate<K,V>) command).getEntries());
            } else if (command instanceof Reply) {
                pending.complete(command.getValue());
            } else {
                V v = executeLocal(command);
                send(caller, factory.newReplyCmd(command.getKey(), v));
            }
            return null;
        }
    }

    @Override
    public String toString(){
        return "Store#"+name+"{"+data.toString()+"}";
    }

    @Override
    public void close(){
        workers.shutdown();
        channel.close();
    }

}
