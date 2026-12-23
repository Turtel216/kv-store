# Replicated key-value store

A distributed key-value store written in Java. It keeps identical copies of its data on 3 or 5 servers
using the [Raft](https://raft.github.io) consensus algorithm, and is designed to stay correct and
available as long as a majority of them are running.

It is a personal project and is not meant for production use.

## Status

This is a work in progress and cannot store data yet.

- [x] Project skeleton and build checks
- [ ] Leader elections: the election logic works, the simulator that tests it under faults is next
- [ ] Log replication and key-value operations
- [ ] Snapshots
- [ ] Storage on disk
- [ ] Running as a real cluster
- [ ] Demo job scheduler built on top of the store

## Main ideas

- **Correctness first.** Without a majority, the store refuses requests instead of risking a wrong answer.
- **Raft as a pure function.** An event goes in, and a new state and a list of actions come out. This
  keeps the protocol separate from the network, the disk and the clock.
- **Replayable failures.** The same Raft code will run on real servers and in a simulator that can replay
  any failure from a seed.

## Building

You need Java 25. The Gradle wrapper takes care of the rest.

```bash
./gradlew check
```

This compiles every module and runs all the tests.
