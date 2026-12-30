# 3. Read the screen through an optional accessibility service

- Status: accepted
- Date: 2026-12-30

## Context

On iPhone each dot contrasts with the content behind it. An ordinary Android overlay cannot see that content, and Android limits its opacity to 80 % so that touches reach the app underneath. Screen recording would ask for consent each time and show a permanent notice.

## Decision

- An accessibility service, off by default, takes a screenshot at most twice a second and reduces it on the GPU to a small grayscale map kept in memory.
- It asks for no window content and no events, and the app has no internet permission.
- Without it, dots follow the light or dark theme and carry a thin outline.

## Consequences

- The app is fully usable without the service.
- Android keeps the process loaded, but idle, while the service is on, even when the dots are off.
