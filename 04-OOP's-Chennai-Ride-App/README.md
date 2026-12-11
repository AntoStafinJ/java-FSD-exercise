# Chennai Ride App (`04-Chennai-Ride-App`)

Core Java 17 OOPs ride-hailing engine simulating one working day in Chennai (Bike, Auto, Cab Economy, Cab Premium) with no external libraries, no Spring, and no database.

## How to Compile and Run

### Windows
```bat
cd 04-Chennai-Ride-App
build.bat
```

### Linux / macOS
```bash
cd 04-Chennai-Ride-App
./build.sh
```

### Manual `javac --release 17`
```powershell
mkdir out
Get-ChildItem -Path src -Filter *.java -Recurse | ForEach-Object { $_.FullName } | Set-Content sources.txt
javac --release 17 -encoding UTF-8 -d out `@sources.txt
java -cp out com.ridehailing.app.ChennaiRideApp
java -cp out com.ridehailing.check.SelfCheck
```

## OOPs Concept Map (Section 1.3)

| OOPs Concept | Where It Appears |
|---|---|
| **Encapsulation** | `private` fields across all classes; `Ride` has no `setStatus()` — transitions happen only via `assignCaptain()`, `markArrived()`, `start()`, `complete()`, `cancel()`, etc. |
| **Abstraction (abstract class)** | `User`, `Vehicle`, `Cab` |
| **Abstraction (interface)** | `Payable`, `Notifier` |
| **Hierarchical inheritance** | `User → Customer / Captain`; `Vehicle → Bike / Auto / Cab` |
| **Multilevel inheritance** | `Vehicle → Cab → CabEconomy / CabPremium` |
| **Runtime polymorphism** | `Vehicle.calculateBaseFare(double, long)` calls overridden `baseFare()`, `perKmRate()`, `perMinuteRate()`, `minimumFare()` |
| **Dynamic dispatch** | `PaymentService.collect(Payable, Money)` invokes `payable.pay(amount)` without `instanceof` |
| **Method overloading** | `Captain` constructors (`this(...)`), `Vehicle` constructors (`this(...)`), `RideService.bookRide(...)`, `Money.of(...)` |
| **Composition** | `Captain` has a `private final Vehicle vehicle` |
| **Aggregation** | `Ride` references `Customer` (via `RideRequest`) and `Captain` |
| **Immutability / value objects** | `Money`, `Location`, `FareReceipt`, `FareEstimate`, `RideRequest`, `TimelineEntry` |
| **Enums with fields & methods** | `VehicleType`, `RideStatus`, `CaptainStatus`, `PaymentMethod`, `CancellationReason` |
| **`static` members** | ID counters (`Customer.idCounter`, `Captain.idCounter`, `Ride.idCounter`), `Money.ZERO`, `FareReceipt.GST_PERCENT`, `EarningsService.COMMISSION_PERCENT`, `ChennaiPlaces` constants |
| **`final` keyword** | `final` classes (`Money`, `Location`, `Bike`, `Auto`, `CabEconomy`, `CabPremium`, `FareReceipt`), `final` methods (`Vehicle.calculateBaseFare`, `User.equals`/`hashCode`), `final` fields |
| **`equals()` / `hashCode()` / `toString()`** | Entity equality by `id` (`User`, `Ride`), registration number (`Vehicle`), value equality (`Money`, `Location`) |
| **Custom exceptions** | Checked `RideHailingException` hierarchy (`InvalidBookingException`, `OutOfServiceAreaException`, `ActiveRideExistsException`, `PaymentPendingException`, `NoCaptainAvailableException`, `CaptainNotEligibleException`, `CaptainBusyException`, `InvalidRideStatusException`, `InvalidOtpException`, `InsufficientWalletBalanceException`) |

## Checked vs Unchecked Exception Design

- **Checked (`RideHailingException` subclasses):** Represent expected business outcomes that the caller must handle gracefully (e.g., `OutOfServiceAreaException`, `NoCaptainAvailableException`, `InsufficientWalletBalanceException`, `InvalidOtpException`). `ChennaiRideApp.main()` catches these and prints friendly messages without crashing.
- **Unchecked (`IllegalArgumentException` / `IllegalStateException`):** Represent programming errors or invariant violations (e.g., negative `Money`, `null` `Location`, malformed Tamil Nadu number plate, reusing a single-use `Payable`). These should fail fast rather than being swallowed by business handlers.
