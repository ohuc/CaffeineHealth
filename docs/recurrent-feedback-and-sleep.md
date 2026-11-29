# Recurrent subjective feedback and adaptive sleep reference

## Scope and scientific status

This feature extends CaffeineHealth's existing PK-based exposure-adaptation reference, not a medical model of physiological tolerance. It learns a person's reported relative caffeine effect; it does not identify receptor occupancy, sleep safety, an alertness threshold, or a required dose. Neither the network nor the sleep reference has been fitted to or validated against a clinical cohort. Subjective feedback is observational and can reflect withdrawal, sleep deprivation, expectations, illness, stress and other variables. The exposure Coach remains descriptive; this model must not be used to increase caffeine intake to chase a curve.

The scientific literature supports the selection of measurements and architecture, not the numerical parameters below. The implementation uses deliberately small, reproducible, bounded models and refuses to activate a learned correction without a historical prediction comparison. This comparison is not equivalent to independent prospective clinical validation.

## Data collection

Use the Home feedback button beside Add consumption. All fields are optional; leave unknown values unselected. The observation time is the time of saving. Prefer routine observations at varied naturally occurring times, including times when there are no unusual symptoms. Do not change caffeine intake to generate training data.

| Field | Encoding | Role |
| --- | --- | --- |
| Relative perceived effect | weaker / usual / stronger (-1, 0, +1) | Supervised label, only if selected |
| Alertness | low / usual / high | Previous observation, context |
| Headache | none / mild / strong | Previous observation, potential withdrawal context |
| Mood | low / usual / high | Previous observation, context |
| Jitteriness | none / mild / strong | Previous observation, context |
| Previous sleep quality | poor / fair / good | Sleep outcome and recurrent context |
| Time since attempting sleep | 1–36 elapsed hours, decimals permitted | Estimate of previous bedtime timestamp |
| Sleep onset latency | 0–360 minutes | Sleep outcome and recurrent context |

A missing ordinal value is -1 internally, not the neutral response. A sleep report needs an approximate bedtime and at least one sleep outcome. Sleep reports are optional and need not include a relative-effect label. The brief form is inspired by the Caffeine Withdrawal Symptom Questionnaire and Consensus Sleep Diary; it is not either validated questionnaire. The form does not capture total sleep duration, wake after sleep onset, or objective sleep measures. These are potential follow-up measurements.

## Recurrent exposure-adaptation model

### Pharmacokinetic prior

The existing caffeine calculator estimates active caffeine mass C(t), using drink start times, durations, absorption and effective half-life. The reference B(t), in mg, follows the existing first-order filter:

`dB/dt = (C(t) - B(t)) / tau`, `tau = 7 days`.

The configured pre-logging habitual consumption seed (mg/day) is converted to an initial mean active mass using `seed * halfLifeMinutes / (1440 * ln(2))`. Seven days remains a heuristic, not a universal biological tolerance constant. No neural-network output changes PK or the half-life.

### Event-driven recurrent network

`FeedbackSequenceModel.kt` implements an echo-state-network-inspired reservoir with eight fixed recurrent units and nine trainable linear readout weights (including the intercept). No pretrained model, remote inference, additional library or GPU is required.

At observation i:

- x_i contains bounded active mass, unadjusted reference, sine/cosine time-of-day, elapsed hours, previous alertness/headache/mood/jitter and their missingness masks. Recent previous sleep quality and latency with missingness masks are also included (reports older than 48 hours are omitted).
- h_i = tanh(W_in x_i + exp(-gapHours/72) W_rec h_(i-1)). W_in is deterministic, and W_rec is a ring recurrence with coefficients 0.5 and 0.2. The recurrent reservoir is fixed.
- z_i = [1, h_i]. The readout prediction is clip(w dot z_i, -1, 1).
- Before observing a reported label y_i, score the prediction on that event. If y_i is present, update the readout using bounded normalized online gradient descent: w <- clip(0.995*w + 0.15*(y_i - prediction)*z_i / ||z_i||^2, -2, 2). Without a label, update the recurrent state but not the readout.

The model accumulates prequential squared errors after the first eight labeled observations. The learned correction is enabled only with at least eight subsequent evaluated labels on at least eight distinct local dates, and only if its cumulative error is less than 90% of the smallest error from three baselines: zero, previous running mean and previous labeled response (persistence). Every evaluation occurs before training on its own target. This is a conservative engineering gate, not a statistical significance test. It can fail indefinitely; the baseline is then retained. The model learns at feedback events rather than predicting clinical tolerance at arbitrary times. Between events the correction evolves deterministically.

The readout target after an event is `-0.2 * prediction * n/(n+24)`, where n is the cumulative number of labeled observations. A weaker predicted effect corresponds to a higher descriptive reference. A smooth one-hour onset and 14-day exponential forgetting are used between observations. The final reference is `T(t) = B(t) * (1 + correction(t))`, with correction bounded to ±20%. All coefficients, caps and time constants are heuristic. Existing two-field legacy feedback retains its earlier bounded calibration when the recurrent gate is not met; new feedback uses the PK baseline in that case. The switch between legacy and learned calibration occurs after an observation at the sampling resolution, so a change of gate state can produce a small discontinuity. The model never reads feedback from after the time of a historical sample; forecast call sites also exclude future observations.

### Scientific validation and falsification

The minimum evidence gate is not proof of improved prediction on future observations. A valid next step is a pre-registered prospective within-person evaluation on chronologically held-out days, comparing MAE/MSE with simple baselines, reporting missingness and checking performance after changes in habits and sleep. A clinical tolerance target would additionally need independent objective measurements, endpoint-specific PK/PD fitting and external validation. If simple predictors perform as well as the RNN, it should remain inactive. Do not equate reported effect strength to objective cognitive performance.

## Adaptive sleep reference

The old implementation increased the reference as the daytime tolerance estimate increased. That relationship is not validated; daytime perceived tolerance and sleep susceptibility are different outcomes. The revised model separates them.

### Population-informed ceiling

Gardiner et al. (2023) estimated a consumption timing of at least 8.8 hours before bedtime for a 107 mg coffee in their meta-analysis. The existing illustrative residual-mass conversion is retained:

`A = 107 * exp(-ln(2) * 8.8 / 5) = approximately 31.6 mg`.

This is a simplified fixed-five-hour elimination conversion of a group timing estimate, not a residual-mass threshold measured or recommended in the paper. It does not account for dose-dependent sleep effects, absorption, individual susceptibility or all sleep outcomes. A later randomized crossover trial (Gardiner et al., 2025) found different effects by dose and timing and no significant sleep effects from 100 mg in that sample. This challenges any claim of a universal 31.6 mg cutoff. The value is kept only as an experimental conservative reference cap, not evidence that exposure below it is safe.

### Individual sleep feedback

Sleep reports are paired with estimated active caffeine at the reported previous bedtime. A night is marked adverse if the person reports poor sleep quality or a latency of at least 30 minutes. The definition is an engineering choice, not an insomnia diagnosis. Compare the observed proportions in higher exposure (>= A/2) versus lower exposure (< A/2) groups. These groups are fixed modelling strata; they are not safe/unsafe classifications. Nearby sleep reports (within 12 hours of the reported bedtime) replace the previous report to reduce duplicate counting. Reports older than 90 days are removed when updating the model.

Require at least three reported nights in each group. Let p_H and p_L be the respective adverse proportions with Beta(1,1) smoothing: `(adverseCount+1)/(count+2)`, and n_min the smaller group size. The target tightening factor is

`F = 1 - 0.5 * max(0, p_H-p_L) * n_min/(n_min+6)`.

With insufficient data use F=1. The factor starts smoothly after the report (1-hour onset) and decays back toward 1 in the absence of new reports (30-day forgetting). It is bounded to [0.5, 1]. The effective reference is

`S(t) = min(manualCapMg, A) * F(t)`.

Daytime perceived tolerance cannot increase this reference. The sleep calibration is not itself an RNN and estimates association, not causation. The factors 0.5, 6, 30 days, 90 days, and latency cutoff are implementation assumptions. A prospective sleep diary with more complete outcomes and adjustment for time of day, stress, sleep schedule and other confounders is needed before interpreting the result as a personalized sleep threshold.

## Settings and application integration

- **Effective bedtime reference:** Settings now shows the computed reference at the next configured bedtime, not merely the stored cap. The same value is used by Home's sleep comparison, the Add serving preview and the revised Coach; the ring widget uses the shared calculation rather than the stored setting. Historical bedtime analytics compare each night with the reference at that night's bedtime.
- **Sleep reference maximum:** The existing setting is retained in mg and editable in 5 mg steps (0–200 mg). It remains the manual maximum and never overwrites the effective reference. With adaptive mode enabled, increasing it beyond A cannot lift the reference above A. When adaptive mode is disabled or not available, the original configured fixed reference is used.
- **Habitual intake before logging:** The existing mg/day seed remains an initial condition, not a fixed tolerance level. Changes to seed, effective half-life, time zone and consumption history deterministically recompute the model from stored observations. Changing bedtime or rota changes which instant is evaluated. Historical estimates use the current profile; there is no versioned historical profile.
- **Personalization status:** The Coach settings show the number of retained observations and whether the recurrent gate is met. A confirmed clear action removes all feedback and resets the calibration without deleting consumption history. The daily Coach ceiling remains a distinct setting; it does not train either model.
- **Home / Overview:** Existing tolerance, active-caffeine, duration and synchronized analytics charts continue to consume the shared model. Time above reference remains a descriptive statistic, not a target for dose optimization.
- **Privacy:** Training and inference are local. Raw subjective reports are part of the existing backup settings string, so exports and any existing backup synchronization include them. Protect backups as sensitive data. Learned weights are rebuilt from observations, not uploaded or persisted as a separate model.

## Backup compatibility

The JSON version remains 1 and Room schema is unchanged. The existing `exposureFeedback` string keeps the `timestamp:strength` prefix, adding optional colon-delimited fields: alertness, headache, mood, jitter, sleep start timestamp, sleep quality, sleep latency, effect-present flag, legacy flag. Old two-field records decode with missing fields and the previous legacy behavior. Up to 256 timestamp-deduplicated observations are retained. Merge imports favor richer current records when an old record has the same timestamp; replacement imports restore the imported observations. Older APKs can read the original prefix, but an export made by an older decoder may discard extended feedback; a sleep-only report is represented as neutral in that older format. Keep the newer backup if downgrading. Android backup round-trip testing is still needed.

## Verification

The standalone Kotlin harness compiled and executed 72 targeted test methods with JVM stubs for Room annotations, Android string resources and JUnit assertions (and the original non-UI category utility). All passed. Tests include synthetic predictable sequences, failure to learn from insufficient/neutral feedback, deterministic training, bounded forgetting, sleep strata requirements, compatibility with old records, reference consistency and future feedback exclusion. This does not test the Android UI or establish real-world predictive accuracy. Full Android Gradle build failed before compilation because `services.gradle.org` could not be resolved. Compose, widgets and Android backup/device tests remain outstanding.

## References

1. Lukoševičius M, Jaeger H. Reservoir computing approaches to recurrent neural network training. *Computer Science Review*. 2009;3:127–149. https://www.sciencedirect.com/science/article/pii/S1574013709000173 — fixed recurrent reservoir and learned readout; does not validate this application's design.
2. Juliano LM et al. Development of the Caffeine Withdrawal Symptom Questionnaire: caffeine withdrawal symptoms cluster into 7 factors. *Drug and Alcohol Dependence*. 2012. https://doi.org/10.1016/j.drugalcdep.2012.01.009 — relevant withdrawal symptom clusters.
3. Sigmon SC et al. Caffeine withdrawal, acute effects, tolerance, and absence of net beneficial effects of chronic administration: cerebral blood flow velocity, quantitative EEG, and subjective effects. *Psychopharmacology*. 2009. https://pubmed.ncbi.nlm.nih.gov/19241060/ — withdrawal and endpoint-specific effects; subjective effects do not directly identify physiological tolerance.
4. Rogers PJ et al. Faster but not smarter: effects of caffeine and caffeine withdrawal on alertness and performance. *Psychopharmacology*. 2013. https://pubmed.ncbi.nlm.nih.gov/23108937/ — alertness and performance, tolerance and withdrawal.
5. Carney CE et al. The Consensus Sleep Diary: standardizing prospective sleep self-monitoring. *Sleep*. 2012;35:287–302. https://doi.org/10.5665/sleep.1614 — prospective sleep latency and quality measurement.
6. Gardiner C et al. The effect of caffeine on subsequent sleep: a systematic review and meta-analysis. *Sleep Medicine Reviews*. 2023;69:101764. https://doi.org/10.1016/j.smrv.2023.101764 — dose and timing evidence, not a measured residual-mass cutoff.
7. Gardiner CL et al. Dose and timing effects of caffeine on subsequent sleep: a randomized clinical crossover trial. *Sleep*. 2025;48:zsae230. https://doi.org/10.1093/sleep/zsae230 — contrasting evidence by dose and timing; 23 male participants, limited generalizability.
