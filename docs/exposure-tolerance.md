# Exposure-adaptation estimate (Home and Overview)

**Not a validated physiological tolerance or safety threshold.** This is an exploratory descriptive metric; time above/below it is not time with/without alertness, withdrawal, toxicity, or sleep impairment. It must not be used to increase caffeine doses. Caffeine tolerance depends on the outcome being measured and individual susceptibility. Consumption logs alone do not measure those outcomes.

## Model

The active amount `C(t)` in mg is obtained from the existing `CaffeineCalculator`, including its oral absorption approximation, personalized elimination half-life, and per-minute subdoses for prolonged consumption. Human pharmacokinetic evidence supports first-order absorption and elimination at ordinary doses, but the application's gastric smoothing modification is not independently validated. Current settings are applied retrospectively; actual historical half-life is unknown.

The chart reference `B(t)` in mg is an exponentially weighted average of *active exposure*, not daily intake:

```
dB/dt = (C(t) - B(t)) / tau
B(t) = B(t0) exp(-(t-t0)/tau) + integral[t0,t] C(s) exp(-(t-s)/tau) ds / tau
```

`tau = 7 days` is the pre-existing app heuristic, retained for continuity. Human repeated-exposure and withdrawal studies support adaptation over days, but neither establishes this parameter or validates B as a tolerance threshold. Seed `B(t0) = habitual intake (mg/day) * half-life (minutes) / (1440 ln 2)` approximates mean steady-state mass under constant input and first-order elimination with complete bioavailability; it is not an exact integral of the app's gastric smoothing model. Seed is held until the first logged local day. Unlogged days after logging begins are assumed to have no new intake (unrecorded real consumption is unknown). The PK dose response is causal; the numerical interpolation does not extend a dose to before its start.

PK is sampled every 5 minutes, with exact drink start times added to avoid backwards interpolation of a newly logged dose. The filter uses the exact solution for a linearly interpolated input over each interval; crossings and daily mean amounts use piecewise-linear interpolation. This is a numerical approximation, not a clinical validation. The existing Home timeline may render coarser historical samples for performance. Timeline snapshots are cached by logs, zone, half-life, seed and coverage; the clock truncates today's statistics to elapsed time. Day boundaries use the selected time zone (23/25-hour DST days are supported). The equality case counts as at/below. Future days have no duration statistics; the Home curve can project logged doses without assuming additional unlogged intake.

Overview uses a common day/week/month partition: mean logged intake in mg/day (zero for unlogged days), mean daily time above the reference in h/day (including carryover from previous days), and optionally mean active amount and reference in mg on their own plot. These latter metrics average daily values, including the elapsed part of today. They do not compare mg/day with mg.

The Coach's pre-existing mg/day adaptation heuristic and sleep threshold are deliberately unchanged: changing its dose recommendations requires endpoint-specific evidence and separate validation. The chart estimate uses the existing tolerance setting, seed and feature access, but is a different descriptive quantity.

## Scientific background and contrary evidence

- *Population pharmacokinetics of caffeine in healthy male adults using mixed-effects models* (2009), DOI [10.1111/j.1365-2710.2008.00976.x](https://doi.org/10.1111/j.1365-2710.2008.00976.x), PMID 19125908: one-compartment first-order absorption/elimination model in 59 male volunteers; not a tolerance model.
- *Pharmacokinetic-pharmacodynamic modeling of caffeine: tolerance to pressor effects* (1993), DOI [10.1038/clpt.1993.3](https://doi.org/10.1038/clpt.1993.3), PMID 8422743: quantitative tolerance model for blood pressure, not a universal subjective or physiological threshold.
- Evans & Griffiths, *Caffeine tolerance and choice in humans* (1992), [PMID 1410146](https://pubmed.ncbi.nlm.nih.gov/1410146/): chronic dosing changed subjective responses, but not all reinforcing effects.
- Juliano & Griffiths, *A critical review of caffeine withdrawal* (2004), [PMID 15448977](https://pubmed.ncbi.nlm.nih.gov/15448977/): typical withdrawal lasts 2–9 days; this does not establish a tolerance time constant.
- *Central and peripheral effects of sustained caffeine use: tolerance is incomplete* (2002), [PMID 12392588](https://pubmed.ncbi.nlm.nih.gov/12392588/): incomplete vascular tolerance and no evidence of cognitive tolerance in the studied protocol; directly cautions against a single generalized threshold.
- *Pharmacokinetics of Caffeine: A Systematic Analysis of Reported Data for Application in Metabolic Phenotyping and Liver Function Testing* (2022), [PMC8914174](https://pmc.ncbi.nlm.nih.gov/articles/PMC8914174/): substantial variability and confounding factors in caffeine kinetics.
