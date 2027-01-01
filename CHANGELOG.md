# Changelog

## [0.5.2] - 2027-01-02

- Taxi fares at night were up to 100 won too low. They are now rounded to the nearest 100 won, as the published fares are: the base fare is 5,800 won from 22:00 and from 02:00, and 6,700 won from 23:00 to 02:00.
- Map tiles with fields this version does not know are read correctly. Everything after such a field was misread before.
- A damaged map tile can no longer keep the app busy for a long time.

## [0.5.1] - 2026-12-24

- The digits of the countdown are no longer cut off at the bottom.
- Web edition: the loading note is removed once the app draws. It stayed on the page before.

## [0.5.0] - 2026-12-24

The theme of this release: an estimate never looks like a fact.

### Trips
- Run times on the airport railroad, GTX-A, Sinbundang, Daegyeong and Gyooeseon lines were far too short and now follow the published ones: Seoul Station to Incheon Airport Terminal 2 takes 66 minutes, not 41.
- The planner no longer rides through a branch where riders have to change trains.
- Trips include the wait for the first train, follow the Sunday timetable on public holidays, and warn about the last train and about lines that run rarely.
- Fares: the Uijeongbu line adds 200 won. No fare is shown for the Sinbundang, GTX-A and Gyooeseon lines and the airport section, which have fare tables of their own; the screen says why.
- Step-free routes no longer contain steps.
- World trips that the operator cancelled are left out.
- Saved trips that this version cannot read are kept aside instead of being overwritten.

### Live information
- Estimated trains are marked `추정`, count in minutes, make no sound and are never announced as arrived.
- Late, damaged or refused answers are never shown as facts. Old reports count from when they were made, a refused bus request no longer reads as "no buses", and a flight without a status no longer reads `정시`.
- Old bus arrivals are marked `지난 정보` and removed after two minutes. Old positions are no longer shown as the current one.
- Station names are matched exactly: 수원시청 is no longer taken for 수원.

### App
- The get-off alert survives changing tabs, vibrates, and says so when a stop was missed.
- Sounds respect silent mode.
- Trip warnings are in Korean and English. Screen reader labels, better contrast, larger buttons, reduced motion, and retry buttons on failed routes.

### Privacy
- API keys no longer appear in error messages, and Android no longer copies them in backups or to a new phone. Backups of an iPhone still include them.

## [0.4.1] - 2026-12-22

- Arrive-by plans (`RoutePlanner.arriveBy`) are now always the trip the planner gives when leaving at the stated departure, and always arrive by the deadline. Before, the refinement could stop one step short and pair a departure with a trip worked out for another departure: on the shipped network, 4 of 210 sampled plans did not match a fresh plan at their departure (one of them for a trip no longer on offer at that time), and 2 of those would arrive after the deadline. A plan that cannot be made to fit is left out. A test on the shipped network now checks this.
- Departure presets in the rail planner (`출근 08:00` and the others) now mean the next time the clock shows that time, instead of that time today even when it has passed: at 20:00 on a Friday, `출근 08:00` is Saturday morning, with Saturday's intervals. The arrival time shown on screen and in the shared text is counted from the preset departure instead of from now.
- The airport board asks for flights from 00:00 in the first hour after midnight, instead of from 23xx, which returned only that night's last flights.
- Kotlin 2.4.21 to 2.5.0, Compose Multiplatform 1.12.2 to 1.13.0, activity-compose 1.13.0 to 1.13.1, Gradle 9.9.3 to 9.9.4; Android compileSdk 37.0 to 37.1, which Compose 1.13 requires.

## [0.4.0] - 2026-11-27

- Line avoidance (`RouteOptions.avoidLines`) and waypoint routing (`RoutePlanner.planVia`): exclude disrupted or crowded lines from Pareto rail searches, or route through ordered intermediate stations with automatic same-line leg merging and hour-aware transfer waits.
- Arrive-by departure solver (`RoutePlanner.arriveBy` / `TimedJourney`): computes latest departure times across Pareto options using fixed-point refinement over hour-dependent headway waits.
- Interactive departure-time presets (`지금`, `출근 08:00`, `낮 13:00`, `퇴근 18:30`, `심야 01:00`) in the rail planner screen so riders can preview rush-hour, midday, and late-night waits and service-hour flags directly in the app and web demo.
- Offline visit-order optimizer (`optimizeOrder`) in `TripPlan` using nearest-neighbor seeding and 2-opt local refinement over great-circle distance.
- Fixed CI version-check path for `BuildInfo.kt`, enabled `main` push/PR triggers, and upgraded Gradle wrapper & dependencies via Dependabot PRs #2 and #3.

## [0.3.0] - 2026-11-21

- Rail trips come as a set: the quickest, and each trip that saves a change for a few more minutes. None of the trips offered is beaten on both time and changes by another. The search runs in rounds, one per change, and an automated test checks it against an exhaustive search over every path on hundreds of random networks. Trips that take much longer than the quickest (more than 20 minutes or half as long again, whichever is more) are not offered.
- The wait at a change follows how often the next line runs at that hour and day, as half its usual interval, instead of a flat three minutes. Each change shows its walk and its wait, and the get-off alert counts both. A trip that starts or changes outside the usual 05:30 to 00:30 service is flagged on screen.
- A relaxed transfer pace for slower walking, prams or luggage: walks between platforms are allowed half as long again, plus a minute. The choice is remembered on the device.
- The rail network is checked as it loads. A hop between unknown stations, an impossible run time, a station off the Earth, a repeated id or a colour that cannot be read is left out or replaced and listed, so damaged data gives a smaller network instead of a crash. The shipped data passes with nothing left out.
- Route shapes from walking, driving and world transit services are read by one shared decoder that keeps every complete point of a damaged or cut-short shape instead of crashing. A world transit itinerary with an unreadable time is left out rather than failing the whole answer, and a walking or driving answer with no shape fails with a clear message.
- Line colours also accept the short `#RGB` form.

## 0.2.0

- Driving directions by vehicle: car, light car, electric car, truck with height and weight limits, motorbike and bicycle, with an option to avoid tolls.
- An electric car's battery on arrival, with a stop at a charger added when the battery would run short. Both are estimates.
- Car parks around the destination, one tap from being the place the route ends.
- A taxi fare estimate for the same trip, at Seoul rates with the late night surcharge.
- Trip planning by day: put places in any order and get the best order, arrival times, stays, costs and notes, saved on the device.
- Nearest police stations, hospitals and fire stations as walking destinations, on the well-lit route.
- Works abroad. Places can be searched worldwide, walking and driving work anywhere, public transport covers cities that publish timetables, and a street map opens on any place.

## 0.1.0

First release.

- Platform boards for every urban rail station in Korea, with the next train, moving trains, per-car load estimates, and sound. When a train arrives, the line's color takes over the page.
- Schematic maps for the capital area, Busan, Daegu, Daejeon and Gwangju, generated from open data, and a national map with real track shapes and administrative borders.
- Rail trip planning that works offline, with measured transfer walks, fares for the capital area, and a get-off alert.
- Walking directions with fastest, step-free and well-lit options.
- Incheon Airport departure and arrival board.
- Bus arrivals for Seoul and other cities.
- Initial consonant search, favorites, recent stations and nearby stations.
- Android APK, an iOS project to build yourself, and a web edition.
