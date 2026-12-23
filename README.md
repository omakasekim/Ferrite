# Ferrite

**[Try it in your browser](https://omakasekim.github.io/ferrite/) · [Download the Android APK](https://github.com/omakasekim/Ferrite/releases/latest)**

전국 도시철도의 다음 열차, 노선도, 길찾기, 걷기, 공항 전광판, 버스 도착을 한 앱에 담았습니다. Kotlin Multiplatform으로 만들었고 Android, iOS, 웹이 같은 코드로 돌아갑니다.

Next trains, network maps, trip planning, walking directions, an airport flight board and bus arrivals for all of Korea, in one app. Built with Kotlin Multiplatform, so Android, iOS and the web run the same code.

![Platform board](docs/images/board.png)

![A train arriving](docs/images/arrival.png)

| 도착 | 노선도 | 길찾기 | 걷기 |
| --- | --- | --- | --- |
| ![preview](docs/images/home.png) | ![preview](docs/images/map.png) | ![preview](docs/images/route.png) | ![preview](docs/images/walk.png) |

| 운전 | 여행 | 해외 (텍사스 포트워스) | 공항 |
| --- | --- | --- | --- |
| ![preview](docs/images/drive.png) | ![preview](docs/images/trip.png) | ![preview](docs/images/abroad.png) | ![preview](docs/images/airport.png) |

[한국어](#한국어) · [English](#english)

---

## 한국어

### 기능

| 기능 | 내용 |
| --- | --- |
| 역 전광판 | 남은 시간을 크게 보여 주고, 도착 시각으로 계산한 열차 위치와 칸별 혼잡도 추정치를 함께 표시합니다. 열차가 도착하면 노선 색이 이 역 표시에서 퍼져 화면을 채웁니다. 접근음, 도착 벨, 문 닫힘 경고음은 보고된 열차와 시연에서만 나며, 추정 열차는 소리를 내지 않습니다. 소리는 끌 수 있고 무음 모드를 따릅니다. 가로와 세로 화면을 모두 지원합니다. |
| 노선도 | 수도권, 부산, 대구, 대전, 광주 943개 역의 직선 노선도입니다. 확대할수록 역 이름이 겹치지 않는 선에서 더 나타납니다. 노선을 고르면 그 노선만 강조합니다. |
| 지도 | 시도와 시군구 경계, 실제 선로 모양에서 거리, 건물, 강, 공원, 한글 지명까지 앱이 직접 그리는 벡터 지도입니다. |
| 길찾기 | 가장 빠른 경로와, 몇 분 더 걸리는 대신 환승이 적은 경로들을 인터넷 없이 찾습니다. 운영기관이 측정한 환승 거리(없는 곳은 평균값으로 추정), 시간대별 배차 간격에 따른 대기 시간, 수도권 거리 비례 요금을 반영합니다. 여유 있게 환승하는 걸음 설정, 앱을 켜 둔 동안의 하차 알림과 경로 공유를 지원합니다. |
| 걷기 | 가장 빠른 길, 지도 기록상 계단 없는 길, 조명과 큰길을 우선한 길을 비교합니다. 계단과 횡단보도 수, 턴별 안내, 가까운 역 출구 번호를 보여 줍니다. |
| 운전 | 승용차, 경차, 전기차, 트럭(높이와 무게 제한), 이륜차, 자전거별 경로를 찾습니다. 통행료 회피, 도착지 주변 주차장으로 바로 안내, 같은 길의 택시 예상 요금을 지원합니다. |
| 전기차 | 도착 시 배터리 잔량을 추정하고, 모자라면 경로 근처 충전소를 경유지로 넣습니다. |
| 여행 | 가고 싶은 곳을 일자별로 넣으면 효율적인 방문 순서로 정렬하고, 도착 시각, 머무는 시간, 비용, 메모를 정리합니다. 기기에 저장됩니다. |
| 안전 | 걷기에서 가까운 경찰서, 병원, 소방서를 바로 고르면 밝은 큰길로 안내합니다. |
| 해외 | 장소 검색, 걷기, 운전, 거리 지도가 전 세계에서 됩니다. 길찾기의 세계 탭은 시간표를 공개한 도시의 버스, 지하철, 열차 경로를 찾습니다. API 키가 필요 없습니다. |
| 공항 | 인천공항 출발과 도착 전광판입니다. 터미널 필터, 편명과 도시 검색, 지연과 결항 표시를 지원합니다. |
| 버스 | 주변 정류장과 도착 정보입니다. 서울은 서울시 서비스, 그 밖의 도시는 국가대중교통정보센터 서비스를 사용합니다. |
| 검색과 저장 | 초성 검색(ㅅㄱㅈ으로 삼각지), 즐겨찾기, 최근 역, 내 주변 역을 지원합니다. |

### 무엇이 실시간이고 무엇이 추정인가

화면의 표시가 데이터의 출처를 항상 알려 줍니다.

| 표시 | 뜻 |
| --- | --- |
| `LIVE` | 운영기관이 보고한 도착 정보입니다. 2분 안에 새 보고가 없으면 추정으로 바뀝니다. 선로 위 열차 위치는 도착 시각으로 계산해 그립니다. 수도권 전철에서 서울 열린데이터광장 키를 넣으면 나옵니다. |
| `추정` | 노선의 평소 배차 간격으로 계산한 값입니다. 키가 없거나 공개 실시간 정보가 없는 도시에서 나옵니다. 실제 열차와 다를 수 있어 분 단위로만 보여 줍니다. |
| `실시간`, `지난 정보` | 버스와 공항에서 받은 정보와 그 시각입니다. 새로 고치지 못한 버스 정보는 `지난 정보`로 바뀌고 2분 뒤 사라집니다. |
| `DEMO`, `시연` | 대본대로 움직이는 예시 데이터입니다. 항공사 이름도 가상입니다. 웹 체험판은 브라우저 보안 규칙 때문에 전광판, 공항, 버스가 이 상태로 움직입니다. |
| `통계 추정` | 칸별 혼잡도입니다. 칸별 혼잡을 공개하는 무료 정보는 없습니다. 서울교통공사의 30분 단위 평균 혼잡도에, 계단 가까운 칸이 더 붐비는 일반적인 모양을 입힌 추정치입니다. |

노선도와 지도, 걷기는 실제 지도 데이터로 동작합니다. 지하철 길찾기는 실제 노선에 평소 배차 간격을 적용한 추정이며, 노선도와 함께 인터넷 없이도 됩니다.

### 이 앱이 모르는 것

- **역별 막차와 첫차.** 시간표가 없습니다. 밤 10시 30분 이후에 타는 경로에는 막차를 확인하라는 안내가, 평소 운행 시간 밖의 경로에는 열차가 없을 수 있다는 안내가 나옵니다.
- **지선과 종점별 배차 간격.** 노선마다 시간대별 평소 간격 하나만 알고 있어, 갈라지는 구간에서는 실제로 더 오래 기다릴 수 있습니다.
- **서해선, 김포골드라인, 9호선의 역 사이 운행 시간.** 거리로 계산한 값이며 공개된 소요 시간과 맞춰 보지 못했습니다.
- **환승 통로 절반.** 환승 노선 쌍 200개 중 99개만 운영기관이 잰 거리입니다. 나머지 101개는 평균값으로 계산하고 화면에 `측정값 없음, 추정`으로 표시합니다.
- **일부 요금.** 신분당선, GTX-A, 교외선, 공항철도의 공항 구간과 수도권 밖은 계산하지 않고 `요금 모름`으로 표시합니다.
- **임시 공휴일.** 정해진 공휴일은 일요일 간격으로 계산하지만, 갑자기 지정된 날은 모릅니다.
- **승강기 상태.** 계단 없는 길은 지도에 기록된 정보만 따릅니다. 기록되지 않은 계단이나 고장 난 승강기, 승강기가 있는 출구는 알지 못합니다.
- **실제 밝기.** 밝은 큰길은 지도에 기록된 조명과 큰길을 우선할 뿐입니다.
- **백그라운드 하차 알림.** 하차 알림은 시간으로 추정하며 앱이 화면에 떠 있는 동안만 울립니다.

### 실시간 키 넣기

키는 무료이고 기기에 저장되며 해당 서비스에만 보냅니다. 앱의 설정 화면에 붙여 넣으면 됩니다. Android에서는 백업과 기기 이전에서 제외됩니다. iPhone에서는 앱 설정의 일부라 기기 백업에 포함됩니다. 수도권 전철과 서울 버스 서비스는 HTTPS를 지원하지 않아, 같은 네트워크에 있는 사람이 키를 볼 수도 있습니다.

| 키 | 받는 곳 | 쓰는 곳 |
| --- | --- | --- |
| 실시간 지하철 인증키 | [서울 열린데이터광장](https://data.seoul.go.kr/dataList/OA-12764/F/1/datasetView.do) | 수도권 전철 전광판 |
| 일반 인증키 | [공공데이터포털](https://www.data.go.kr/data/15095093/openapi.do) | 공항 운항, 버스 도착 |

버스 도착은 공공데이터포털에서 서울 버스와 국가대중교통정보센터 서비스를 각각 신청해야 합니다.

### Android 설치

[최신 릴리스](https://github.com/omakasekim/Ferrite/releases/latest)에서 `Ferrite-버전.apk`를 받아 설치합니다. Android 8.0 이상이 필요합니다. 처음이면 출처를 알 수 없는 앱 설치를 허용해야 합니다. 함께 올라가는 `.sha256` 파일로 내려받은 파일을 검증할 수 있습니다.

### Android 에뮬레이터에서 직접 빌드

```bash
./gradlew :androidApp:installDebug
```

JDK 21 이상과 Android SDK 37이 필요합니다. 빠르게 보려면 `:androidApp:installRelease`를 쓰세요. 서명 키를 지정하지 않으면 디버그 키로 서명합니다.

### iPhone과 iPad

iOS는 패키지를 배포하지 않습니다. 이 저장소의 파일로 직접 빌드합니다.

1. Mac에 Xcode와 JDK 21 이상을 설치합니다.
2. `iosApp/iosApp.xcodeproj`를 Xcode로 엽니다.
3. Signing & Capabilities에서 본인의 Team을 고릅니다. 다른 사람이 쓰던 번들 ID와 겹치면 `dev.omakasekim.ferrite`를 본인 것으로 바꿉니다.
4. 실행 대상으로 기기나 시뮬레이터를 고르고 Run을 누릅니다. 첫 빌드는 공용 코드를 컴파일하느라 몇 분 걸립니다.

App Store나 TestFlight로 배포하려면 Apple Developer Program에 가입한 뒤 Xcode에서 Product, Archive, Distribute App 순서로 진행합니다. 위치 권한 문구와 평문 HTTP 예외는 `iosApp/iosApp/Info.plist`에 있으며, 예외는 HTTP만 지원하는 공공 서비스 두 곳으로 한정했습니다. 심사 때 이 사유를 적어 주세요.

Xcode가 JDK를 찾지 못하면 빌드 전에 `JAVA_HOME`을 Xcode 스킴의 환경 변수나 `~/.zshenv`에 넣으세요.

### 웹 체험판 빌드

```bash
./gradlew :shared:wasmJsBrowserDistribution
```

결과물은 `shared/build/dist/wasmJs/productionExecutable`에 생기며 정적 호스팅에 그대로 올릴 수 있습니다. 주소에 `?station=삼각지&line=S4`, `?tab=map`, `?walkFrom=왕십리&walkTo=뚝섬`, `?driveFrom=왕십리&driveTo=강남`, `?trip=서울역,강남,잠실`을 붙이면 해당 화면으로 바로 열립니다.

---

### 알아 둘 점

- 실시간 열차 도착, 버스 도착, 항공편 현황에는 공공데이터 키가 필요합니다. 키나 연결이 없으면 전광판은 평소 배차 간격으로 추정합니다. 칸별 혼잡도는 키가 있어도 항상 추정치입니다.
- 전기차 도착 배터리 잔량과 택시 요금은 차종·거리·심야 할증 기준의 추정치입니다. 배터리는 64kWh 차량의 평균 전비를 가정하며, 도로 정체, 추위, 난방에 따라 크게 달라질 수 있습니다.
- 앱 화면은 한국어입니다. 역 이름과 놓치면 안 되는 길찾기 경고에는 영어가 함께 나옵니다.

---

## English

### Features

| Feature | What it does |
| --- | --- |
| Platform board | The wait in large type, with trains drawn where their arrival times put them and a load estimate for each car. When a train arrives, the line's color spreads from this station's marker across the page, with an approach chime, arrival bell and door warning for reported and sample trains. Estimated trains make no sound. Sounds can be turned off and follow silent mode. Works in both orientations. |
| Network maps | Octilinear maps of 943 stations in the capital area, Busan, Daegu, Daejeon and Gwangju. Station names appear as you zoom, only when they have room. Picking a line highlights it. |
| Map | A vector map the app draws itself, from province borders and real track shapes down to streets, buildings, rivers, parks and Korean place names. |
| Trip planning | The quickest trip, and the trips that take a few minutes longer with fewer changes, computed on the device with no connection. Uses the operator's measured transfer walks where there are any and an average elsewhere, waits that follow each line's interval at the hour you travel, and the capital area's distance fares. Includes a relaxed transfer pace, a get-off alert while the app is on screen, and sharing. |
| Walking | Compares the fastest route, one with no steps on the map, and one that prefers lit streets and main roads. Shows stairs and crossings, turn-by-turn directions, and the nearest station exit. |
| Driving | Routes by vehicle: car, light car, electric car, truck with height and weight limits, motorbike and bicycle. Avoids tolls on request, goes straight to a car park near the destination, and estimates the taxi fare for the same trip. |
| Electric cars | Estimates the battery on arrival, and adds a charger near the route as a stop when it would run short. |
| Trips | Put places in by day, and get the best order to visit them, with arrival times, stays, costs and notes, saved on the device. |
| Safety | When walking, the nearest police stations, hospitals and fire stations are one tap away, on the well-lit route. |
| Abroad | Place search, walking, driving and street maps work worldwide. The world tab finds buses, subways and trains in cities that publish timetables. No API keys are needed. |
| Airport | Incheon departures and arrivals, with terminal filters, search by flight or city, and delays and cancellations marked. |
| Bus | Nearby stops and arrivals, from Seoul's service in Seoul and the national transit center elsewhere. |
| Search and saving | Search by initial consonants (`ㅅㄱㅈ` finds 삼각지), favorites, recent stations, stations near you. |

### What is live and what is estimated

A tag on screen always says where the numbers come from.

| Tag | Meaning |
| --- | --- |
| `LIVE` | Arrivals reported by the operator. With no new report for two minutes the board goes back to an estimate. Trains on the strip are drawn from those arrival times. Appears on capital area lines once you add a Seoul open data key. |
| `추정` (estimate) | Worked out from how often the line usually runs. Appears with no key, and in cities with no public live feed. A real train may differ, so it is shown in whole minutes. |
| `실시간` (live), `지난 정보` (old) | On buses and flights, with the time of the report. Bus arrivals that cannot be refreshed turn to `지난 정보`, and go after two minutes. |
| `DEMO`, `시연` | Scripted sample data, with fictional airline names. In the web edition, browser security rules keep boards, the airport and buses in this state. |
| `통계 추정` (statistical estimate) | The per-car load. No free public source reports this. It combines the operator's half-hourly average for the station with the usual shape of a train, fuller near the stairs. |

Maps and walking run on real map data. Trip planning applies usual intervals to the real network, so its times are estimates. It and the network maps also work offline.

### What the app does not know

- **First and last trains at each station.** It has no timetable. Trips that board after 22:30 say to check the last train, and trips outside usual hours say there may be none.
- **How often each branch runs.** It knows one usual interval per line and time of day, so the wait on a branch can be longer.
- **Run times on the Seohae line, Gimpo Goldline and Line 9.** They are worked out from distance and have not been checked against published journey times.
- **Half of the transfer walks.** Operators have measured 99 of the 200 pairs of lines you can change between. The other 101 use an average, marked `측정값 없음, 추정` (not measured, estimate).
- **Some fares.** Sinbundang, GTX-A, the Gyooeseon, the airport section of AREX and every city outside the capital area show `요금 모름` (fare unknown).
- **Holidays declared at short notice.** Regular public holidays use Sunday intervals.
- **Lifts.** The step-free route follows what the map records. It cannot know about unrecorded steps, a broken lift, or which station exit has one.
- **How bright a street really is.** The well-lit route only prefers streets the map records as lit, and main roads.
- **Get-off alerts in the background.** The alert goes by the clock and only sounds while the app is on screen.

### Live data keys

Keys are free, are stored on the device, and are sent only to the service they are for. Paste them into the app's settings screen. On Android they are left out of backups and phone-to-phone transfers. On iPhone they are part of the app's settings, so a device backup includes them. The capital area train service and the Seoul bus service do not support HTTPS, so someone on the same network could see the key.

| Key | Where | Used for |
| --- | --- | --- |
| Realtime subway key | [Seoul Open Data Plaza](https://data.seoul.go.kr/dataList/OA-12764/F/1/datasetView.do) | Capital area boards |
| General key | [Korean open data portal](https://www.data.go.kr/data/15095093/openapi.do) | Flights and buses |

For buses, apply for the Seoul bus and national transit center services separately on the portal.

### Install on Android

Get `Ferrite-version.apk` from the [latest release](https://github.com/omakasekim/Ferrite/releases/latest). It needs Android 8.0 or later, and you may have to allow installs from unknown sources. The `.sha256` file in the same release verifies it.

### Build for Android or an emulator

```bash
./gradlew :androidApp:installDebug
```

This needs JDK 21 or later and Android SDK 37. `:androidApp:installRelease` runs much faster, and signs with the debug key if no signing key is set.

### iPhone and iPad

There is no prebuilt iOS package. You build it from these files.

1. Install Xcode and JDK 21 or later on a Mac.
2. Open `iosApp/iosApp.xcodeproj` in Xcode.
3. Under Signing & Capabilities, pick your team. If the bundle ID is taken, change `dev.omakasekim.ferrite` to your own.
4. Choose a device or simulator and press Run. The first build takes a few minutes to compile the shared code.

To distribute through the App Store or TestFlight, join the Apple Developer Program, then use Product, Archive and Distribute App in Xcode. The location prompt and the plain HTTP exceptions are in `iosApp/iosApp/Info.plist`. The exceptions cover only the two public services that have no HTTPS, which is worth stating in App Review notes.

If Xcode cannot find a JDK, set `JAVA_HOME` in the scheme's environment or in `~/.zshenv`.

### Build the web edition

```bash
./gradlew :shared:wasmJsBrowserDistribution
```

The output in `shared/build/dist/wasmJs/productionExecutable` can go on any static host. Adding `?station=삼각지&line=S4`, `?tab=map` or `?walkFrom=왕십리&walkTo=뚝섬`, `?driveFrom=왕십리&driveTo=강남` or `?trip=서울역,강남,잠실` opens that screen directly.

## New in 0.5.0

- **Estimates never look like facts**: estimated trains are marked, silent and never announced as arrived; old arrivals and positions are marked or removed; a refused request says so.
- **Trips the way trains run**: published run times on five lines (Seoul Station to Incheon Airport Terminal 2 takes 66 minutes, not 41), changes at branches, the first wait, public holidays, and warnings about the last train and rare service.
- **Fares are right or not given**: lines with fare tables of their own show the reason instead of a number.
- **Get-off alert** that survives changing tabs, vibrates, and admits a missed stop.

## Fixed in 0.4.1

- `RoutePlanner.arriveBy` returns only plans that arrive by the deadline when leaving at the departure they give.
- Departure presets mean the next time the clock shows them, and the arrival shown counts from the preset.
- The airport board no longer starts at 23xx in the first hour after midnight.

## New in 0.4.0

- **Line avoidance & via-station routing**: `RouteOptions.avoidLines` excludes disrupted or crowded lines from Pareto rail searches, and `RoutePlanner.planVia(from, via, to, options)` chains multi-stop rail journeys with same-line leg merging and hour-aware transfer waits.
- **Arrive-by solver & departure-time presets**: `RoutePlanner.arriveBy` computes the latest departure for a target arrival timestamp using fixed-point refinement over hour-dependent headways, and the rail planner screen now offers one-tap departure presets (`지금`, `출근 08:00`, `낮 13:00`, `퇴근 18:30`, `심야 01:00`).
- **Offline multi-stop trip optimizer**: `optimizeOrder` in `TripPlan` applies nearest-neighbor seeding + 2-opt local improvement offline.

## New in 0.3.0

**Trips that trade time for changes.** The rail planner returns every trip that no other trip beats on both time and number of changes, quickest first, and the screen offers each as a choice (최단 시간, 환승 1회, 환승 없음). The search works in rounds: round k finds the quickest way to every platform with exactly k changes, starting from where the round before stopped, and keeps only what beats every earlier round. Trips that take more than 20 minutes, or half as long again, beyond the quickest are not offered. The single best trip for a preference (`RoutePlanner.plan`) and its options (`RoutePlanner.options`) work as before.

**Waits that depend on the hour.** A change costs the walk between platforms, measured or average, plus the expected wait for the next train, which is half that line's usual interval at that time and day. Changing onto line 6 at 08:07 on a weekday costs a 2.5 minute wait, and at noon a 4 minute wait. A trip that starts or changes outside the usual 05:30 to 00:30 service is flagged.

**A relaxed transfer pace.** The `여유 있게 환승` choice next to the trip options allows half as long again for each walk between platforms, plus a minute, for slower walking, prams or luggage. It is remembered on the device.

**Data that cannot crash the app.** The rail network is checked as it loads, and anything that cannot be right is left out and listed in `TransitNetwork.issues` instead of stopping the app. Shapes from the walking, driving and world transit services go through one decoder (`Polyline`) that keeps every complete point of a damaged or cut-short shape.

The tests for all of this, including a comparison of the round-based search with an exhaustive search over every path on hundreds of random networks, run with:

```bash
./gradlew --no-daemon :shared:testAndroidHostTest
```

The web edition builds with `./gradlew --no-daemon :shared:wasmJsBrowserDistribution`, into `shared/build/dist/wasmJs/productionExecutable`.

## How it is built

| Part | What it does |
| --- | --- |
| `shared/src/commonMain` | All screens and logic, in Kotlin with Compose Multiplatform |
| `shared/src/androidMain`, `iosMain`, `wasmJsMain` | Network, sound, location and storage for each platform |
| `androidApp`, `iosApp` | Thin app wrappers |
| `tools/` | The data pipeline, in Python |

The maps are generated, not traced. `tools/extract_lines.py` turns open rail data into one clean graph per line and removes the jumps left by express services. `tools/layout_schematic.py` evens out station spacing with stress majorization, then routes each run of track across an octilinear grid with bends priced in, and improves the result with local search. `tools/build_geo.py` and `tools/build_network.py` write the files the app loads. Sounds are synthesized in code, so there are no recordings.

Run the tests with:

```bash
./gradlew :shared:testAndroidHostTest
```

They include checks against things anyone can verify on a real map, such as station counts per line and which lines meet at an interchange.

## Versioning

Bug fixes bump the third number, and performance improvements or critical fixes bump the second. See [CHANGELOG.md](CHANGELOG.md), and [NOTICE.md](NOTICE.md) for data and font licenses. The code is under the MIT license.

### Limitations

- Live train arrivals, bus arrivals and flight status need a key. With no key or no connection, boards estimate from usual intervals. Car loads are always estimates.
- Electric-vehicle arrival battery percentages and taxi fares are estimates. The battery figure assumes a 64 kWh car at average consumption, and traffic, cold and heating can change it a lot.
- The app's screens are in Korean. Station names and the trip warnings that matter most are also in English.
