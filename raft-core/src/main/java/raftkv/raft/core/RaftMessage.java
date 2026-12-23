package raftkv.raft.core;

import java.util.List;

/**
 * Messages between nodes. They are one-way: a reply is just another message.
 *
 * <p>
 * The core tolerates loss, duplication and reordering of all of them. In
 * replies, {@code term} is the sender's
 * current term and {@code requestTerm} echoes the request, so late replies can
 * be told apart and ignored.
 */
public sealed interface RaftMessage {

    /**
     * The sender's current term, or for a pre-vote request the term the sender
     * would move to.
     */
    long term();

    /**
     * Asks for a vote, or with {@code preVote} asks whether a vote would be
     * granted.
     */
    record VoteRequest(long term, boolean preVote, long lastLogIndex, long lastLogTerm) implements RaftMessage {

        public LogPosition lastLogPosition() {
            return new LogPosition(lastLogTerm, lastLogIndex);
        }
    }

    record VoteReply(long term, long requestTerm, boolean preVote, boolean granted) implements RaftMessage {
    }

    /**
     * Replicates entries from the leader. A heartbeat is the same message, usually
     * with no entries.
     *
     * @param round the leader's read round, echoed in the reply so the leader knows
     *              which round it confirms
     */
    record AppendRequest(
            long term, long prevLogIndex, long prevLogTerm, List<LogEntry> entries, long leaderCommit, long round)
            implements RaftMessage {

        public AppendRequest {
            entries = List.copyOf(entries);
        }
    }

    /**
     * Answers an {@link AppendRequest}. On a rejection, {@code conflictIndex} and
     * {@code conflictTerm} help the
     * leader find where the logs agree.
     */
    record AppendReply(
            long term, long round, long prevLogIndex, boolean success, long matchIndex, long conflictIndex,
            long conflictTerm) implements RaftMessage {
    }

}
