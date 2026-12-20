---
hide:
  - toc
---

# Performance

How long Scoreline's code takes and how much memory it uses, measured by benchmarks for every release and, when the code changed, every night.

<div id="benchmark-history" data-repository="https://github.com/4Source/scoreline-minecraft-mod">
  <p>The charts need JavaScript.</p>
</div>

## How to read it

- **Time** is calculated. Every run uses another machine, but measures the old and the new version on the same one, so each point is the one before it multiplied by that run's ratio. Steps of a few percent can be noise.
- **Memory** is what one call allocates, as measured. Less than 1 byte counts as 0. Changes are in percent, except when a benchmark that allocated nothing now allocates 8 bytes or more: then the bytes are shown, because growth from 0 has no percentage.
- **An empty and a filled dot above each other** mean that the benchmark itself changed: the two values measure different things. Such steps don't count in the percentages unless you switch that off.
