# How the dots move

The Regular pattern follows measurements of the dots in the [video Apple published](https://www.apple.com/newsroom/2024/05/apple-announces-new-accessibility-features-including-eye-tracking/) when it announced Vehicle Motion Cues, tracked frame by frame. The code is written from scratch. One iPhone point is treated as one dp.

## Measured

| What | Value |
| --- | --- |
| Dot diameter | 11.4 |
| Pattern | Staggered lattice, 86.3 between columns and 234.6 between rows |
| Resting column | 24 from each edge |
| Direction | Follows inertia: left turn to the right, right turn to the left, acceleration down, braking up |
| After a movement | The pattern stays where it stopped; it does not spring back |
| Visible at rest | Only the outermost column |
| Visible in motion | Up to about 136 from the edge, with dots shrinking towards the middle |
| While turning | A wide band where dots enter, a narrow one where they leave |
| Band opening and closing | About 0.09 s and 0.22 s time constants |
| Grayscale | The inverse of the brightness behind the dot |

## Chosen

Apple gives no figures for these, so they are a judgement:

- how far the dots move for a given acceleration (`GAIN`, `MAX_SPEED`, `DEAD_ZONE`);
- the Dynamic pattern, made from descriptions of it: three depths, scattered, at different speeds;
- larger dots (1.5 times the size) and more dots (twice as many rows).

## From sensors to dots

1. Gravity gives the horizontal plane, so the phone can be held at any tilt and bumps in the road are left out.
2. The rest of the acceleration is split into sideways and forward, relative to the screen.
3. A 1.5 Hz low-pass filter drops engine and road vibration. Fast rotations are held back, because that is the hand moving the phone.
4. The result sets the speed of the pattern. Below 0.15 m/s² nothing moves and nothing is drawn.
