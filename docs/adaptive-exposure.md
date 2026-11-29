# Adaptive exposure reference, sleep display, and Coach review

## Scope

These are experimental descriptive estimates, not measured physiological tolerance, clinical sleep thresholds, alertness predictions, or dose recommendations. The previous seven-day low-pass exposure model remains documented in `exposure-tolerance.md`. The optional subjective feedback changes only the descriptive reference, not the pharmacokinetic parameters. All durations use the existing five-minute timeline with crossing interpolation and local-calendar boundaries.

## Sleep reference

Gardiner et al. (2023) performed a systematic review/meta-analysis of 24 studies; their meta-regression estimated a separation of 8.8 h before bedtime for a 107 mg coffee dose to avoid a reduction in total sleep time. As an illustrative residual mass under instantaneous absorption and a fixed 5 h elimination half-life, this becomes

`A = 107 mg * exp(-ln(2) * 8.8 / 5) = approximately 31.6 mg`.

This conversion is a new modeling assumption, not a threshold measured or validated by the publication. It deliberately does not increase with a user's assumed half-life. The user's existing configured limit `L` is preserved; `K = min(L,A)` is the cap for the experimental sleep reference. At time `t`, with the nonnegative exposure-adaptation reference `B(t)`,

`S(t) = (K + clamp(B(t), 0, K)) / 2`.

The factor 1/2 is a conservative, unvalidated design choice: low adaptation tightens the reference, high adaptation never loosens the original configured or literature-derived cap. When adaptation is disabled, use the configured limit unchanged. A randomized trial (Gardiner et al., 2025) found sleep effects varied with dose and timing in moderate habitual consumers. Weibel et al. (2021) found different results under repeated use and an earlier last dose, illustrating why habitual adaptation does not establish a universal sleep threshold. The Home graph plots the time-varying reference and uses the next-bedtime reference for its bedtime comparison. The Coach uses the same formula in its no-additional-dose forecast. Legacy fixed-limit Add forecasts, widgets and bedtime analytics remain unchanged; their labels refer to the original configured threshold, not the adaptive curve. Neither curve guarantees undisturbed sleep.

## Subjective feedback

A button beside Add consumption records the current timestamp and a three-level perceived-effect rating `r_i` (-1 weaker, 0 usual, +1 stronger). The prompt asks about perceived effect, not objective alertness or confirmed physiological tolerance. It must not be used to adjust the elimination half-life or to infer that a dose is necessary. Rogers et al. (2013) found alertness effects and withdrawal depend on habitual intake; Evans & Griffiths (1992) found tolerance to subjective effects after chronic caffeine. Subjective responses are therefore confounded by withdrawal, sleep, expectations, and other factors. These studies motivate recording ratings; they do not fit or validate the update rule below.

For elapsed time `u_i = (t-t_i)` in hours, use `g(u)=0` for `u<=0` and `g(u)=(1-exp(-u))*exp(-u/336)` otherwise. Define

`m(t) = 1 + clamp(-0.05 * sum_i(r_i*g(u_i)), -0.2, 0.2)`

`B(t) = m(t) * T(t)`

where `T(t)` is the existing unadjusted exposure filter. The 5% coefficient, 1 h onset, 14 day decay, and +/-20% bound are explicitly heuristic, not fitted pharmacodynamics. This is a bounded subjective calibration of a descriptive proxy, not a validated estimator of tolerance. Ratings never alter active caffeine estimates or samples before their timestamp. The 256 newest distinct timestamps are retained in local settings, with a clear-feedback action; clearing or pruning old observations can change historical calibrated estimates. The existing habitual seed remains in mg/day and is converted by the existing model; the current reference is displayed in mg.

## Coach review and conservative infeasibility bound

A 12 h period above a habitual exposure proxy has no established benefit or validated relationship to alertness. The Coach therefore does not recommend additional immediate-release caffeine to reach that duration, calculate a redosing schedule, or advise an abrupt washout. When the experimental tolerance setting is on, it forecasts the remainder of the local day with already logged caffeine only, compares next-bedtime residual with `S(bedtime)`, and shows the logged intake against the configured daily ceiling (100/200/300/400 mg in the UI). 400 mg is a general-population adult upper intake level cited by EFSA, not a target or personalized safe allowance. The older Coach is unchanged when experimental tolerance is off.

Let `b = max(0, daily_ceiling - logged_mg)`. Any additional active caffeine from at most `b` mg of future intake is bounded above by `b`; a nonnegative addition cannot lower the unadjusted low-pass reference, and feedback multipliers are positive and fixed for the scenario. Hence, on the sampled model, an optimistic upper bound on the remaining time above the reference can be obtained by giving the existing exposure curve a constant `b` mg offset, with no absorption delay or elimination, and without increasing adaptation. Add elapsed actual time above the reference to this optimistic remaining duration. If even this relaxed duration is below 12 h, the 12 h target is infeasible under the daily budget in the modeled scenario. The converse is not true. The bound also ignores sleep constraints; it cannot establish that a target is feasible or safe. No additional dose amount or timing is output. A missed target alone is not a reason to take caffeine. If the budget limits the bound despite sufficient time remaining, or the daily ceiling has been reached, and caffeine was actually logged, the review suggests gradual reduction rather than chasing the reference. An infeasible target caused only by insufficient time remaining is not evidence of high tolerance. Withdrawal can occur after abrupt reduction; Juliano & Griffiths (2004) review its onset and duration. No specific taper or washout schedule is prescribed.

## Backup compatibility

Room schema unchanged. JSON version stays 1. Optional settings keys `exposureFeedback` (timestamp:rating pairs separated by semicolons) and `coachDailyCeilingMg` (integer, clamped to 0–400) default to empty feedback and 400 mg if missing. Merge import unions observations by timestamp (incoming wins on duplicate), retaining the newest 256; if a legacy backup lacks a ceiling, preserve the current ceiling. Replace imports with a settings object reset missing keys to defaults. Old versions ignore the new keys and will not preserve them if re-exporting a backup. Legacy files without a settings object keep existing settings, consistent with the existing importer. Android backup round-trip not yet tested.

## Literature and falsification / validation needs

- Gardiner et al. (2023). The effect of caffeine on subsequent sleep: A systematic review and meta-analysis. *Sleep Medicine Reviews* 69, 101764. https://doi.org/10.1016/j.smrv.2023.101764
- Gardiner et al. (2025). Dose and timing effects of caffeine on subsequent sleep: a randomized clinical crossover trial. *Sleep* 48(4). https://doi.org/10.1093/sleep/zsae230
- Weibel et al. (2021). The impact of daily caffeine intake on nighttime sleep in young adult men. *Scientific Reports* 11. https://doi.org/10.1038/s41598-021-84088-x
- Rogers et al. (2013). Faster but not smarter: effects of caffeine and caffeine withdrawal on alertness and performance. https://pubmed.ncbi.nlm.nih.gov/23108937/
- Evans & Griffiths (1992). Caffeine tolerance and choice in humans. https://pubmed.ncbi.nlm.nih.gov/1410146/
- Juliano & Griffiths (2004). A critical review of caffeine withdrawal. https://doi.org/10.1007/s00213-004-2000-x
- EFSA. Caffeine safety summary. https://www.efsa.europa.eu/en/topics/topic/caffeine

The model must be evaluated prospectively against independently collected sleep measures (e.g. sleep onset latency, sleep duration) and specific behavioral endpoints, with held-out data and comparison against a no-adaptation baseline. Subjective feedback alone is not an independent validation of a model calibrated on it. If the adaptive model does not improve out-of-sample prediction or calibration over a simpler model, reject or revise it. Do not treat an exposure proxy as a therapeutic target.
