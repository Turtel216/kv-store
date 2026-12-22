package raftkv.raft.core;

/**
 * Messages between nodes. They are one-way: a reply is just another message.
 *
 * <p>The core tolerates loss, duplication and reordering of all of them. In replies, {@code term} is the sender's
 * current term and {@code requestTerm} echoes the request, so late replies can be told apart and ignored.
 */
public sealed interface RaftMessage {

    /** The sender's current term, or for a pre-vote request the term the sender would move to. */
    long term();

    /** Asks for a vote, or with {@code preVote} asks whether a vote would be granted. */
    record VoteRequest(long term, boolean preVote, long lastLogIndex, long lastLogTerm) implements RaftMessage {

        public LogPosition lastLogPosition() {
            return new LogPosition(lastLogTerm, lastLogIndex);
        }
    }

    record VoteReply(long term, long requestTerm, boolean preVote, boolean granted) implements RaftMessage {}
}
