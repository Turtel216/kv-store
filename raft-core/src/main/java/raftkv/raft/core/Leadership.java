package raftkv.raft.core;

import java.util.List;
import raftkv.raft.core.Action.AppendLog;
import raftkv.raft.core.Action.Send;
import raftkv.raft.core.RaftMessage.AppendReply;
import raftkv.raft.core.RaftMessage.AppendRequest;

/** The leader's side of keeping its term: heartbeats, and stepping down when a majority stops answering. */
final class Leadership {

    private Leadership() {}

    /**
     * Takes the lead of the current term and tells the peers at once. The no-op entry gives the term an entry of
     * its own, which the leader needs before it can commit entries from earlier terms or serve reads.
     */
    static StepResult becomeLeader(RaftState state) {
        LogEntry noOp = LogEntry.noOp(state.log().lastIndex() + 1, state.currentTerm());
        Role.Leader leader = Role.Leader.start(state.config());
        RaftState leading = state.withLog(state.log().append(List.of(noOp))).withRole(leader);
        return StepResult.of(leading, new AppendLog(List.of(noOp)))
                .then(current -> sendHeartbeats(current, leader));
    }

    static StepResult onTick(RaftState state, Role.Leader leader) {
        Role.Leader aged = leader.tick();
        RaftState ticked = state.withTimer(state.timer().tickAsLeader()).withRole(aged);
        if (!aged.heardFromMajority(state.config())) {
            return stepDown(ticked);
        }
        return aged.heartbeatDue(state.config()) ? sendHeartbeats(ticked, aged) : StepResult.of(ticked);
    }

    /** Any reply in the leader's own term shows the follower still accepts it, even a rejection. */
    static StepResult onAppendReply(RaftState state, NodeId follower, AppendReply reply) {
        return switch (state.role()) {
            case Role.Leader leader when reply.term() == state.currentTerm() ->
                    StepResult.of(state.withRole(leader.replyFrom(follower)));
            case Role.Follower _, Role.PreCandidate _, Role.Candidate _, Role.Leader _ -> StepResult.of(state);
        };
    }

    /**
     * Without replies from a majority within the minimum election timeout, this leader may be cut off while the
     * others elect a new one. It steps down so it stops acting as leader (D-4). Its term stays, so nothing is
     * persisted.
     */
    private static StepResult stepDown(RaftState state) {
        return StepResult.of(state.withRole(Role.Follower.withoutLeader()));
    }

    /**
     * Sends every peer an append request with no entries.
     *
     * <p>Until replication arrives, the request points at the leader's last entry and carries nothing, so it
     * only asserts leadership. Replication will build it from each follower's next index instead.
     */
    private static StepResult sendHeartbeats(RaftState state, Role.Leader leader) {
        AppendRequest heartbeat = new AppendRequest(state.currentTerm(), state.log().lastIndex(),
                state.log().lastTerm(), List.of(), state.commitIndex(), leader.round());
        List<Action> sends = state.config().peers().stream()
                .<Action>map(peer -> new Send(peer, heartbeat))
                .toList();
        return StepResult.of(state.withRole(leader.heartbeatSent()), sends);
    }
}
