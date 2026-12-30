# Diagnostic log

`Journal.kt` writes one line per event, `time event key=value ...`, in two files of 1 MB at most. Get it with
"Share Log" in the app, or over USB: `adb pull /sdcard/Android/data/app.motioncues/files/log`.

| Event | Tells |
| --- | --- |
| `ride` | Android saw a ride start or end; `delivered_after_secs` is only the delivery delay, not how long detection took |
| `detection`, `error` | Ride detection registered, or what failed |
| `dots_on`, `window`, `dots_off` | When the dots showed, and whether in the trusted (adaptive contrast) window |
| `motion` | About a minute of use: peak and RMS acceleration, `bands` (% of time under 0.15/0.5/1/2/3/over 3 m/s²), `moving_secs` of `secs`, `limit_secs` at top speed, `cpu_ms`, battery |
| `PROBLEM_MARKED` | The user pressed "Mark a Problem": look at the lines around it |
| `crash`, `previous_exit` | Crashes, and why Android ended the process (`reason` is `ApplicationExitInfo.REASON_*`; 16 is an app update) |

Tuning: many `limit_secs` or a high `moving_secs` share on calm rides means `GAIN` is too high; low `moving_secs` with
`bands` above 0.5 m/s² means too low.

The log holds no location, no screen contents and no names of other apps.
