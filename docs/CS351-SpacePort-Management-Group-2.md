# Client & Communication

The client application, the protocol, networking and notifications. The code is in
`../src/java/communication` and its unit tests are in `src/unitTest/communication/`. This part does not
depend on any other part of the project: the rest of the server plugs into it through two things.

### Github Repo Link:
https://github.com/CammyClancy/CS351-Spaceport-Management-Group-2
## Project setup in IntelliJ

`../src/java` is the Sources Root and `src/unitTest` is the Test Sources Root. Each folder inside them is
the start of a package name, e.g. `src/java/communication/client` is the package `communication.client`.

The `.idea` folder is not in git, so after cloning, each person marks the two roots once: right-click
`../src/java` -> Mark Directory as -> Sources Root, and `src/unitTest` -> Mark Directory as -> Test Sources
Root. Then open any test and press Alt+Enter on `@Test` -> "Add JUnit 5 to classpath".

## Plugging in the rest of the server

1. **Handle commands:** implement `communication.network.CommandHandler` and pass it to the server:

   ```java
   PortWanderServer server = new PortWanderServer(8080, 20, new MySpaceportCommandHandler());
   server.start();
   ```

   `handle(request, client)` is called from many client threads at once, so it must be thread-safe.
   Use `request.getArgument(i)` for IDs and `request.getPositiveNumber(i)` for amounts. Return
   `Response.ok(...)` or `Response.error(...)`. Use `Response.ok(message, lines)` for tables.

2. **Send notifications:** after a successful operation (or a departure), call

   ```java
   server.getNotifications().broadcast("T001 departed from BAY_02");
   ```

   It returns straight away, so it's safe to call from any thread.

`HELLO`, `QUIT`, `VIEW_CLIENTS` and the admin-permission check are handled here and never reach your
`CommandHandler`.

## Protocol

One message per line.

| Message      | Format                                                                  | Example                                                            |
|--------------|-------------------------------------------------------------------------|--------------------------------------------------------------------|
| Request      | `COMMAND arg1 arg2`                                                     | `LOAD_CARGO T001 25`                                               |
| Response     | `OK message` or `ERR message`, then `DATA line` (0 or more), then `END` | `OK 2 transports` / `DATA T001 DOCKED` / `DATA T002 READY` / `END` |
| Notification | `NOTIFY text`                                                           | `NOTIFY T001 departed`                                             |

The full command list with arguments is in `protocol/CommandType.java`.

## Running

- Server: run `communication.network.PortWanderServer` from the project folder (port 8080). It saves
  when it shuts down: press Ctrl+C if it runs in a terminal, or use IntelliJ's Stop button (check once
  that the Stop button saves on your machine: manual test M16 in `Testing.md`).
- Client: run `communication.client.ClientApp`, or add the program argument `--admin` for an admin
  terminal.
- Tests: right-click `../src/unitTest` -> Run 'All Tests'. What each test checks, and the manual test
  plan, are in `Testing.md`.

## Starting data and saving

When the server starts it loads `spaceport-data.ser`, the save file from the last run. If there is no
save file, it starts with three docking bays (`BAY_01` to `BAY_03`), two maintenance teams (`TEAM_A` and
`TEAM_B`) and no transports; an administrator adds transports with option 20.

Saving happens on shutdown, even if a terminal or the departure monitor did not stop in time. The save
locks the resources and every transport, so it always holds one consistent moment (a transfer is never
half-saved). If a stuck operation holds a lock, saving gives up after 10 seconds and leaves the previous
save file as it was. A save file that cannot be read at start-up is moved to
`spaceport-data.ser.<date-time>.bak`, and earlier backups are never overwritten. The server then starts
with the defaults.