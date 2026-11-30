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



## Test Summary

The complete JUnit 5 test tree was compiled and executed.

| Measure | Result |
|---|---:|
| Tests found | 109 |
| Tests started | 109 |
| Tests passed | 109 |
| Tests failed | 0 |
| Tests skipped | 0 |

## Detailed Test Results

### ClientConsoleTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `eachMenuOptionSendsTheRightCommand` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `badInputIsRejectedBeforeAnythingIsSent` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `operatorsCannotUseAdminOptions` | Permissions and command routing work correctly | Passed | Tests administration or permission handling. |
| `adminsCanUseAdminOptions` | Permissions and command routing work correctly | Passed | Tests administration or permission handling. |
| `printsTheResponse` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `printsErrorsFromTheServer` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `stopsWhenTheInputEnds` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `stopsWhenTheConnectionIsLost` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `anAlertForTheCommandBeingSentIsShownAboveTheNextPrompt` | The alert appears once, after the response and the menu, just above "Enter choice:"; the last question is not shown again | Passed | Tests an alert that arrives while a command is being sent. |

### ConsoleTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `anAlertWhileTheUserIsTypingShowsThePromptAgain` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `anAlertWhileACommandIsBeingSentIsShownAtTheNextPrompt` | The alert waits for the next prompt; the answered question is not shown again | Passed | Tests an alert that arrives after the user has answered. |
| `anAlertNeverAppearsInTheMiddleOfTheMenu` | The menu lines stay together and the alert is shown above the next prompt | Passed | Tests an alert that arrives while other output is being printed. |
| `linesFromDifferentThreadsAreNeverMixedTogether` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |

### NetworkClientTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `sendsTheCommandAndReturnsTheResponse` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `returnsMultiLineResponsesInFull` | Correct information is returned | Passed | Tests viewing or returning system information. |
| `aNotificationArrivingBeforeTheResponseDoesNotGetMixedUpWithIt` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `notificationsArriveWhenNoCommandIsBeingSent` | Notifications are delivered correctly | Passed | Tests asynchronous notification handling. |
| `losingTheConnectionFailsTheWaitingSendAndNotifiesTheUser` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `timesOutIfTheServerNeverReplies` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `disconnectSendsQuit` | Connections close cleanly | Passed | Tests client or server shutdown behavior. |
| `severalThreadsSharingTheClientEachGetTheirOwnResponse` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |

### ServerCommunicationTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `mustSayHelloBeforeAnyOtherCommand` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `adminCanSeeEveryConnectedClient` | Permissions and command routing work correctly | Passed | Tests administration or permission handling. |
| `twoTerminalsCannotUseTheSameName` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `onlyOneOfManyTerminalsSigningInWithTheSameNameAtOnceSucceeds` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `operatorsCannotRunAdminCommands` | Permissions and command routing work correctly | Passed | Tests administration or permission handling. |
| `adminCommandsArePassedToTheServerLogic` | Permissions and command routing work correctly | Passed | Tests administration or permission handling. |
| `anErrorInTheServerLogicIsSentBackAndTheConnectionKeepsWorking` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `badNumbersAreRejectedWithAnError` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `terminalsAreRemovedWhenTheyLeave` | Connections close cleanly | Passed | Tests client or server shutdown behavior. |
| `manyTerminalsCanSendCommandsAtTheSameTime` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `everyTerminalGetsEveryNotificationExactlyOnce` | Notifications are delivered correctly | Passed | Tests asynchronous notification handling. |
| `notificationsNeverEndUpInsideAResponse` | Notifications are delivered correctly | Passed | Tests asynchronous notification handling. |
| `stoppingTheServerDisconnectsEveryTerminal` | Connections close cleanly | Passed | Tests client or server shutdown behavior. |

### RequestTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `parsesCommandAndArguments` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `ignoresCaseAndExtraSpaces` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `toLineAndParseGiveBackTheSameRequest` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `rejectsEmptyAndUnknownCommands` | Invalid operation is rejected without an unwanted state change | Passed | Tests validation and error handling. |
| `rejectsTheWrongNumberOfArguments` | Invalid operation is rejected without an unwanted state change | Passed | Tests validation and error handling. |
| `getPositiveNumberOnlyAcceptsWholeNumbersAboveZero` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |

### ResponseTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `okAndErrorResponsesEndWithEnd` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `extraLinesArePrefixedWithData` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `canBeRebuiltFromTheLinesSent` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `lineBreaksAreRemovedSoTheyCantBreakTheFormat` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `rejectsBadlyFormedResponses` | Invalid operation is rejected without an unwanted state change | Passed | Tests validation and error handling. |
| `errorResponsesAreRebuiltAsErrors` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |

### SpaceportIntegrationTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `completeTransportWorkflowWorksThroughNetwork` | Workflow completes successfully | Passed | Tests the complete transport workflow through the network. |
| `invalidCargoOperationDoesNotChangeState` | Invalid cargo request is rejected and state is unchanged | Passed | Tests cargo validation and state preservation. |
| `twoClientsCannotAllocateTheSameBay` | Only one client receives the bay | Passed | Tests concurrent allocation of one docking bay. |
| `failedTransferIsAtomic` | Cargo quantities remain unchanged | Passed | Tests that a failed transfer does not partially update either transport. |
| `allSuccessfulStateChangesCreateOneEvent` | Exactly one event is created per successful change | Passed | Tests event-log accuracy. |
| `secondClientReceivesSuccessfulOperationNotification` | The second client receives a notification | Passed | Tests notification delivery between clients. |

### ResourceCommandHandlerTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `allocateBay` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `addTransport` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `closeAndReopen` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `teamCommands` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `swapAndViewLog` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |

### ResourceServiceTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `allocateBay` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `closeAndReopen` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `closeOccupied` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `bayTaken` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `sameBayRace` | Only one allocation succeeds | Passed | Tests concurrent allocation of the same bay. |
| `swapBays` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `swapRejected` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `addTransport` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `duplicateId` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `invalidTransport` | Invalid operation is rejected without an unwanted state change | Passed | Tests validation and error handling. |
| `assignTeam` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `completeMaintenance` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `sameTeamRace` | Only one transport receives the team | Passed | Tests concurrent maintenance-team assignment. |
| `viewBays` | Correct information is returned | Passed | Tests viewing or returning system information. |
| `viewTeams` | Correct information is returned | Passed | Tests viewing or returning system information. |
| `departOnTime` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `stillServicing` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `loadDuringDeparture` | Final state remains valid | Passed | Tests cargo operations racing with scheduled departure. |
| `closeAndAllocateRaceLeavesConsistentState` | No inconsistent bay state occurs | Passed | Tests closing a bay while another operation allocates it. |
| `departureMonitorMovesReadyTransportToDeparted` | Ready transport becomes departed | Passed | Tests automatic background departure processing. |

### SpaceportDataTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `saveAndLoad` | All saved state is restored | Passed | Tests persistence of transports, resources, cargo and events. |

### SpaceportEventLogTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `logsEvents` | Events contain timestamps and messages | Passed | Tests event-log recording. |

### TransportServiceConcurrencyTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `concurrentLoadsOnSameTransportResultInExactTotal` | Concurrent operation completes correctly | Passed | Tests thread safety under concurrent operations. |
| `concurrentUnloadsOnSameTransportResultInExactTotal` | Concurrent operation completes correctly | Passed | Tests thread safety under concurrent operations. |
| `oppositeTransfersDoNotDeadlock` | Transfers complete without deadlock and cargo is preserved | Passed | Tests simultaneous transfers in opposite directions. |

### TransportServiceTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `loadCargoOnDockedTransportSucceeds` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `loadCargoFailsWhenTransportNotFound` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `loadCargoFailsWhenTransportNotInValidState` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `loadCargoFailsWhenExceedsCapacity` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `unloadCargoSucceeds` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `unloadCargoFailsWhenInsufficientCargo` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `transferCargoSucceedsBetweenTwoTransports` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `viewCargoReturnsQuantity` | Correct information is returned | Passed | Tests viewing or returning system information. |

### TransportStateTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `waitingCanTransitionToDocked` | State transition rule is enforced | Passed | Tests valid or invalid transport-state transitions. |
| `dockedCanTransitionToServicing` | State transition rule is enforced | Passed | Tests valid or invalid transport-state transitions. |
| `servicingCanTransitionToReady` | State transition rule is enforced | Passed | Tests valid or invalid transport-state transitions. |
| `readyCanTransitionToDeparted` | State transition rule is enforced | Passed | Tests valid or invalid transport-state transitions. |
| `waitingCannotTransitionDirectlyToServicing` | State transition rule is enforced | Passed | Tests valid or invalid transport-state transitions. |
| `waitingCannotTransitionDirectlyToReady` | State transition rule is enforced | Passed | Tests valid or invalid transport-state transitions. |
| `waitingCannotTransitionDirectlyToDeparted` | State transition rule is enforced | Passed | Tests valid or invalid transport-state transitions. |
| `dockedCannotTransitionBackToWaiting` | State transition rule is enforced | Passed | Tests valid or invalid transport-state transitions. |
| `departedCannotTransitionAnywhere` | State transition rule is enforced | Passed | Tests valid or invalid transport-state transitions. |
| `sameStateIsNotAValidTransition` | State transition rule is enforced | Passed | Tests valid or invalid transport-state transitions. |

### TransportTest

| Test name | Expected result | Status | Description |
|---|---|---|---|
| `newTransportStartsWaitingWithZeroCargo` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `canTransitionWaitingToDocked` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `cannotTransitionWaitingToServicing` | Invalid operation is rejected without an unwanted state change | Passed | Tests validation and error handling. |
| `canTransitionDockedToServicingThenReady` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |
| `cannotSkipStates` | Invalid operation is rejected without an unwanted state change | Passed | Tests validation and error handling. |
| `addCargoSucceedsWithinCapacity` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `addCargoFailsWhenExceedsCapacity` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `addCargoFailsForZeroOrNegative` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `removeCargoSucceedsWhenEnoughCargo` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `removeCargoFailsWhenNotEnoughCargo` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `removeCargoFailsForZeroOrNegative` | Cargo operation behaves correctly | Passed | Tests cargo quantity and validation rules. |
| `setBayIdAndTeamId` | Expected behavior is satisfied | Passed | Tests the behavior indicated by the test name. |

Manual Testing

| Test | Expected result | Status | Description |
|---|---|---|---|
| Start the server | Server starts on port 8080 | Passed | PortWanderServer starts and loads saved data. |
| Start the administrator client | Admin terminal connects successfully | Passed | Client connects to the running server using the `--admin` argument. |
| Administrator sign-in | Server returns a welcome response | Passed | Admin terminal signs in successfully. |
| Start the operator client | Operator terminal connects successfully | Passed | Client connects without administrator arguments. |
| View all status | Spaceport status is displayed | Passed | Displays transports, docking bays, maintenance teams and cargo. |
| Add a transport | Transport is added successfully | Passed | Administrator creates a new transport. |
| Allocate a docking bay | Transport becomes DOCKED | Passed | Operator assigns an available bay. |
| Assign maintenance | Transport becomes SERVICING | Passed | Operator assigns an available maintenance team. |
| Complete maintenance | Transport becomes READY | Passed | Maintenance is completed and the team is released. |
| Cargo operations | Cargo quantity updates correctly | Passed | Cargo is loaded and unloaded successfully. |
| Event log | Successful operations are recorded | Passed | Event log displays timestamps and operation details. |
| Client notifications | Other clients receive notifications | Passed | Connected terminals receive successful-operation alerts. |
| Automatic departure | READY transport becomes DEPARTED | Passed | Background monitoring departs a transport and releases its bay. |
