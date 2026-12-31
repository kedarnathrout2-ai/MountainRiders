# Mountain Rider 3D

Android game: ride a motorbike down endless mountain roads. Stylised low-poly 3D, drawn with OpenGL ES 2.0.

Package: `com.mountainrider.game3d`. Landscape. No internet permission. No paid or downloaded assets. Sound is made in the app.

## Build

Pushes to `main` build a debug APK on GitHub Actions and publish it as a release named `build-N`
(file `MountainRider3D-debug-build-N.apk`).

## Phase 1 (this build, first playable)

Done:
- Endless procedural mountain road with green slopes, rocks, pines, snowy distant ranges, sky, clouds and fog
- Low-poly bike from simple shapes: lean, suspension bob, brake and headlight glow, fake shadow
- Steering, accelerator, front and rear brakes, horn, nitro
- Road keeps the bike on track; going off road slows it; crashing into trees or rocks ends the ride
- Dashboard: speed, gear 1-5, fuel (empty = game over), distance, nitro bar, minimap
- Five cameras: third person, first person, handlebar, side, orbit
- Day and night cycle; weather Sunny, Fog, Rain, Snow
- Main menu, Start ride, Free ride (endless, best distance saved), Career, Bike garage, Map select, Missions, Settings
- Garage: 3 bikes (Adventure, Sports, Dirt) with different bodies, 6 paint colours, 3D preview you can drag, engine/brakes/suspension upgrades, buying with coins
- Maps: Green Forest Mountain, Snow Valley, Sunset Highway playable
- Five missions with progress and coin rewards
- Settings: graphics Low/Medium/High/Ultra, 30/60 FPS, sound on/off, weather
- Pause menu, 3-2-1-GO countdown, mission-complete message
- Coins, bikes, upgrades, best distance and settings saved on the phone

Not yet tested on a real phone.

## Left for later phases

Phase 2:
- More maps: Himalayan roads, desert mountain, waterfall mountain, rocky hill roads, village mountain roads
- More bikes
- Bridges and tunnels
- More game modes

Phase 3:
- Rider and avatar customisation
- Achievements
- Polish: sound, effects, balance
