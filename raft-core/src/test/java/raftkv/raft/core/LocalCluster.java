package raftkv.raft.core;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.IntStream;
import raftkv.common.SplitMix64;

/**
 * A few nodes wired together in memory for tests: messages arrive at once and in order, unless an isolated node
 * sends or should receive them. The simulator replaces this with real faults and virtual time.
 *
 * <p>After every step it checks INV-1 across the whole cluster: no two nodes ever lead the same term.
 */
final class LocalCluster {

    private record Envelope(NodeId from, NodeId to, RaftMessage message) {}

    private final Map<NodeId, RaftState> nodes = new TreeMap<>();
    private final Map<Long, NodeId> leaderOfTerm = new TreeMap<>();
    private final Set<NodeId> isolated = new TreeSet<>();
    private final Deque<Envelope> inFlight = new ArrayDeque<>();

    private LocalCluster(List<NodeId> members, SplitMix64 rng) {
        IntStream.range(0, members.size()).forEach(i -> {
            RaftConfig config = RaftConfig.of(members.get(i), members);
            nodes.put(members.get(i), RaftState.start(config, HardState.INITIAL, RaftLog.EMPTY, rng.fork(i)));
        });
    }

    static LocalCluster of(int size, long seed) {
        List<NodeId> members = IntStream.rangeClosed(1, size).mapToObj(i -> NodeId.of("n" + i)).toList();
        return new LocalCluster(members, new SplitMix64(seed));
    }

    /** Ticks every node once, then delivers messages until none are left. */
    void tick() {
        List.copyOf(nodes.keySet()).forEach(node -> step(node, new Event.Tick()));
        while (!inFlight.isEmpty()) {
            Envelope envelope = inFlight.removeFirst();
            step(envelope.to(), new Event.MessageReceived(envelope.from(), envelope.message()));
        }
    }

    void run(int ticks) {
        IntStream.range(0, ticks).forEach(ignored -> tick());
    }

    /** Ticks until some node leads, and returns it. */
    NodeId awaitLeader(int maxTicks) {
        return IntStream.range(0, maxTicks)
                .mapToObj(ignored -> {
                    tick();
                    return leaders();
                })
                .filter(leaders -> leaders.size() == 1)
                .map(List::getFirst)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no leader after " + maxTicks + " ticks"));
    }

    /** Cuts the node off: everything it sends or should receive is lost. */
    void isolate(NodeId node) {
        isolated.add(node);
    }

    void heal() {
        isolated.clear();
    }

    RaftState node(NodeId node) {
        return nodes.get(node);
    }

    List<NodeId> members() {
        return List.copyOf(nodes.keySet());
    }

    /** The nodes that currently believe they lead, sorted by ID. */
    List<NodeId> leaders() {
        return nodes.entrySet().stream()
                .filter(entry -> entry.getValue().role() instanceof Role.Leader)
                .map(Map.Entry::getKey)
                .toList();
    }

    /** The leader every node agrees on, if they all do. */
    Optional<NodeId> agreedLeader() {
        List<Optional<NodeId>> views = nodes.values().stream().map(RaftState::leaderId).distinct().toList();
        return views.size() == 1 ? views.getFirst() : Optional.empty();
    }

    private void step(NodeId node, Event event) {
        StepResult result = RaftCore.step(nodes.get(node), event);
        nodes.put(node, result.state());
        checkOneLeaderPerTerm(node, result.state());
        result.actions().stream()
                .filter(Action.Send.class::isInstance)
                .map(Action.Send.class::cast)
                .filter(send -> !isolated.contains(node) && !isolated.contains(send.to()))
                .forEach(send -> inFlight.addLast(new Envelope(node, send.to(), send.message())));
    }

    private void checkOneLeaderPerTerm(NodeId node, RaftState state) {
        if (state.role() instanceof Role.Leader) {
            NodeId first = leaderOfTerm.putIfAbsent(state.currentTerm(), node);
            if (first != null && !first.equals(node)) {
                throw new InvariantViolation("INV-1", first + " and " + node + " both led term " + state.currentTerm());
            }
        }
    }
}
