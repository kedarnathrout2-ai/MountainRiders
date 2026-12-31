# Mountain Rider 3D

Android game: ride a motorbike down endless mountain roads. Stylised low-poly 3D, drawn with OpenGL ES 2.0. This is a stylised mobile version, not photo-realistic.

Package: `com.mountainrider.game3d`. Landscape. No internet permission. No paid assets. All sound is made in the app. One free bike model is built in (see Credits).

## Build

Pushes to `main` build a debug APK on GitHub Actions and publish it as a release named `build-N`
(file `MountainRider3D-debug-build-N.apk`).

## Phase 2 (this build, realism and gameplay pass)

Done:
- Bike frame, forks and wheels now come from a free CC0 low-poly bike model (texture colours baked into the mesh). Falls back to the built-in shapes if the file cannot be read. Kit parts (sport fairing, off-road bars) are not drawn on this model yet
- Engine sound made in code and tied to the ride: rev counter follows speed and gear, throttle, gear-shift dip, burble on throttle lift. Each bike has its own engine voice (Adventure twin, Sports inline-four, Dirt single)
- Road sounds: tyre roll (rougher on gravel), wind, rain hiss in rain or snow, brake hiss, nitro whoosh, horn
- Coin, fuel and nitro pickup sounds, crash thump
- Bike parts are more detailed: fork sliders, engine fins, seat, exhaust, lamp, and per-part shine (paint, dark plastic, chrome and glass, rider)
- Visible suspension: front fork and rear wheel travel up and down with bumps and braking
- Body kits in the garage: Stock, Sport fairing, Off-road (crash bars, bash plate, tall front fender). Free to try
- Neon underglow under the bike (Medium and above; colour follows the kit or paint)
- Coins, fuel cans and nitro refills lie on the road ahead, placed by the road itself so it never ends. Collect them by riding over them
- Coins collected in a ride go into your saved total when the ride ends; the HUD shows the count
- Graphics Low/Medium/High/Ultra. Shine and underglow only on Medium and up; low-memory phones start on Low or Medium

Not done yet (see PHASES.md): PBR materials and normal maps, bloom, motion blur, contact shadow, guard rails, bushes, mountain colour bands, dust, exhaust and spark particles, wet-road reflection, height fog.

Not yet tested on a real phone.

## Phase 1 (first playable)

- Endless procedural mountain road with green slopes, rocks, pines, snowy distant ranges, sky, clouds and fog
- Low-poly bike from simple shapes: lean, suspension bob, brake and headlight glow, fake shadow
- Steering, accelerator, front and rear brakes, horn, nitro
- Road keeps the bike on track; going off road slows it; crashing into trees or rocks ends the ride
- Dashboard: speed, gear 1-5, fuel (empty = game over), distance, nitro bar, minimap
- Five cameras: third person, first person, handlebar, side, orbit
- Day and night cycle; weather Sunny, Fog, Rain, Snow
- Main menu, Start ride, Free ride (endless, best distance saved), Career, Bike garage, Map select, Missions, Settings
- Garage: 3 bikes (Adventure, Sports, Dirt), 6 paint colours, 3D preview you can drag, engine/brakes/suspension upgrades, buying with coins
- Maps: Green Forest Mountain, Snow Valley, Sunset Highway playable
- Five missions with progress and coin rewards
- Settings: graphics Low/Medium/High/Ultra, 30/60 FPS, sound on/off, weather
- Pause menu, 3-2-1-GO countdown, mission-complete message
- Coins, bikes, upgrades, best distance and settings saved on the phone

## Left for later phases

See PHASES.md for the full list. In short: more maps, more bikes, bridges and tunnels, rider customisation, achievements.

## Credits

- Bike model: "Yet Another PSX Style Low-poly Bike" by Duhgless, https://duhgless.itch.io/yet-another-psx-style-low-poly-bike , licence Creative Commons Zero v1.0 Universal (CC0). Converted offline into `app/src/main/assets/bike.bin` with the bike's textures baked into vertex colours. Copy used from a public mirror: github.com/SCANDAL9/disaster-ficct.
