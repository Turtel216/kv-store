package raftkv.raft.core;

import java.util.List;

/**
 * Something the caller must do for the core.
 *
 * <p>The action contract. The caller runs actions strictly in list order. Every {@link Persistence} action must
 * be synced to disk before the next action of another kind starts. The next event is processed only after the
 * whole list has finished. If a persistence action fails, the process must halt without retrying.
 */
public sealed interface Action {

    /** Actions that change what is on disk. They must be durable before any later action of another kind runs. */
    sealed interface Persistence extends Action {}

    /** Stores the term and vote. {@code votedFor} is null when this node has not voted in the term. */
    record PersistHardState(long term, NodeId votedFor) implements Persistence {}

    record AppendLog(List<LogEntry> entries) implements Persistence {

        public AppendLog {
            entries = List.copyOf(entries);
        }
    }

    record Send(NodeId to, RaftMessage message) implements Action {}

    /** The known leader changed. {@code leaderId} is null when no leader is known in the term. */
    record LeaderChanged(long term, NodeId leaderId) implements Action {}
}
