package raftkv.raft.core;

import java.util.Objects;

/** Something that happened to a node. The core turns each event into a new state and a list of actions. */
public sealed interface Event {

    /** Time passed. The node runtime and the simulator send one per tick, so the core never reads a clock. */
    record Tick() implements Event {}

    record MessageReceived(NodeId from, RaftMessage message) implements Event {

        public MessageReceived {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(message, "message");
        }
    }
}
