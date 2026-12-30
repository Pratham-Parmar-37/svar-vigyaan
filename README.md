# Svar Vigyaan

Native Android app and live wallpaper for a sunrise-aligned Swara and Pancha Tatva display.

## Implemented
- Calculates local apparent sunrise and the following sunrise on-device.
- Divides that solar-day interval into 60 normalized Ghatis and 24 equal 2.5-Ghati Swara cells.
- Uses the agreed Tatva sequence and proportions: Akasha 4/60, Vayu 8/60, Agni 12/60, Jala 16/60, Prithvi 20/60 of each Swara period.
- Calculates a low-precision geocentric Sun/Moon elongation, indicative Tithi/Paksha and illuminated fraction.
- Applies the user's three-Tithi Ida/Pingala alternation at the Tithi prevailing at sunrise.
- Displays the active Swara, Tatva, moon phase and a 4×6 live wallpaper grid.
- Requests device location permission; when no location is available it uses a Mumbai coordinate fallback.

## Build
GitHub Actions builds a debug APK on pushes to `main` and on manual dispatch. The APK is uploaded as the `svar-vigyaan-debug-apk` workflow artifact.

## Accuracy notes
This is an initial functional prototype, not an authoritative Panchang. Sunrise is a NOAA-style apparent-horizon approximation. The Moon position uses a compact low-precision orbital model, so Tithi transitions near boundaries and exact phase timestamps can differ from a full ephemeris or a chosen Panchang ayanamsha/convention. The Tithi/Paksha mapping reflects the project's agreed three-Tithi rule, not a measurement of the user's actual nasal airflow. Live wallpaper refreshes while visible on a minute cadence.

Build workflow is defined in `.github/workflows/android.yml`; each new push to `main` runs the Android build and publishes a downloadable workflow artifact.
