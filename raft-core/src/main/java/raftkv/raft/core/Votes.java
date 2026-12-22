package raftkv.raft.core;

import java.util.Collections;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * The nodes that granted a vote or pre-vote, the candidate included. Duplicated replies count once.
 *
 * @param granted the voters, sorted by ID
 */
public record Votes(SortedSet<NodeId> granted) {

    public Votes {
        granted = Collections.unmodifiableSortedSet(new TreeSet<>(granted));
    }

    /** The votes of a candidate that has only voted for itself. */
    public static Votes self(NodeId self) {
        return new Votes(new TreeSet<>(List.of(self)));
    }

    public Votes add(NodeId voter) {
        TreeSet<NodeId> more = new TreeSet<>(granted);
        more.add(voter);
        return new Votes(more);
    }

    public boolean reach(int quorum) {
        return granted.size() >= quorum;
    }
}
