# Testing

Port Wander is tested with JUnit 5 unit, concurrency, integration, persistence and manual tests.

## Running the tests

In IntelliJ, right-click `src/unitTest` and select **Run 'All Tests'**.

## Automated coverage

- Transport states, cargo limits, state transitions and validation
- Bay allocation, exchanges, closure and reopening
- Maintenance team assignment and completion
- Cargo loading, unloading and transfer
- Event-log entries and notifications
- Client protocol and permissions
- Persistence, save consistency and unreadable save backups
- Server shutdown and clean data saving
- Concurrent operations involving the same transport, bay or team
- Scheduled departures running while terminal operations occur

## Concurrency

Concurrency tests use multiple real threads released together by a latch. They repeat operations, force
contention and verify that the final system state is consistent regardless of operation order.

The implementation uses:

- Synchronised transport operations
- Transport locks in a fixed ID order for cargo transfers
- A shared resource lock for bays, teams and departures
- A synchronised event log
- Thread pools for client connections

Every concurrent test has a timeout so deadlocks fail instead of hanging the suite.

## Persistence

Tests verify that the server:

- Starts with default bays and teams when no save file exists
- Loads `spaceport-data.ser` when it is valid
- Moves unreadable saves to timestamped `.bak` files
- Keeps multiple unreadable save backups
- Saves consistent transport, cargo, bay, team and event-log state

## Manual testing

Run `communication.network.PortWanderServer`, then start terminals with
`communication.client.ClientApp`. Add `--admin` to the client arguments for an administrator terminal.

Delete `spaceport-data.ser` before testing defaults. Verify terminal operations, notifications, cargo
limits, bay and team allocation, departures, permissions, concurrent commands, shutdown saving and
unreadable save recovery.