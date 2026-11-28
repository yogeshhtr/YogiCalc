# Yogi Calc 🧮

<img src="icon_preview.png" width="120" align="right" />

**Every kind of maths, made easy.** A scientific calculator, calculus without tricky typing, equation and matrix
solvers, statistics, a graph plotter, unit converters with Nepali units and dates, and a built-in **mutated
particle-swarm optimiser (PSO)**. No ads, no account, works offline.

## 🧮 Calc
* Basic and scientific keys, with a live answer as you type.
* Type naturally: `2πr`, `3(x+1)`, `sin 30`, `5!`, `20%`, `√2`, `2^-3`, `|x−3|`.
* DEG/RAD switch with exact special angles (sin 180° = 0, tan 90° = error, as a Casio does).
* **S⇔D** gives the exact form: 0.75 → 3/4, 1.5708 → π/2, 0.866 → √3/2. **ENG** gives engineering notation.
* **Easy keys** open fill-in boxes, so there's no difficult syntax:
  * `∫dx` integral (limits can be ∞) · `d/dx` derivative with its exact formula · `Σ` sum or Π product, also
    infinite · `lim` limit, also at ∞ · `x=?` every real root of an equation.
* Type an equation directly: `x^3 − 2x = 5` lists all the solutions.
* Memory: `a = 12`, `rate = 13%`, and your own functions, `f(x) = x² + 1` or `area(r) = πr²`, usable everywhere.
* 60+ functions: hyperbolic, nCr/nPr, gcd/lcm, mod, gamma, beta, erf, normal probability, root(x, n), log(x, base), random…
* History of the last 80 sums.

## ∫ Solve: fill in the boxes
| Tool | What it does |
|---|---|
| ∫ Integral | Adaptive Gauss–Kronrod, infinite ranges, removable holes, error estimate |
| ∬ Double integral | Inner limits can depend on x (circles, triangles) |
| d/dx Derivative | Exact symbolic f′(x) and f″(x), value, tangent line, min/max test |
| lim Limit | Left, right and two-sided, at ∞ too |
| Σ Sum & product | Finite or infinite, with tail correction for slow series |
| x=? Equation | Every real root in a range (sign changes and touching roots) |
| xⁿ Polynomial | All roots, complex too; vertex and discriminant for quadratics |
| { } Equation system | Linear systems exactly (also "no solution" / "infinitely many"); non-linear by Newton |
| ▦ Matrix | det, inverse, transpose, A×B, A±B, Aⁿ, rank & RREF, eigenvalues, solve A·x = B |
| 📊 Statistics | Mean, median, mode, quartiles, SD, skewness…; linear, quadratic, cubic, exponential, power and log fits with R² |
| 〰 Differential equation | dy/dx = f(x, y) by 4th-order Runge–Kutta, with a table |
| ≈ Taylor series | Polynomial approximation to any order, from exact derivatives |
| 🔢 Number facts | Prime factors, divisors, Roman numerals, binary/hex, **lakh/crore** words |
| 📐 Formulas | 40 formulas (hydropower, Manning, Darcy, water hammer, EMI, SIP, VAT, BMI, physics…). **Solve for any letter**, or add your own |

## 📈 Graph
Up to 3 curves. Drag, pinch to zoom, tap to trace (value and slope). Roots, turning points and intersections are
marked automatically.

## 🔁 Convert
17 categories: length, area, weight, volume, temperature, speed, time, **flow** (m³/s, cusec, MLD…), pressure,
energy, power, force, density, data, angle, frequency and fuel use.
* 🇳🇵 Nepali units: **ropani-aana-paisa-daam**, **bigha-kattha-dhur**, **tola-lal**, dharni-ser-pau, mana-pathi-muri,
  haat and kos. Land is also shown the traditional way (e.g. 2-5-1-3 R-A-P-D).
* 📅 **BS ↔ AD** dates (BS 1975–2100) with weekday and the days between two dates.
* 🔢 Number bases 2, 8, 10, 16 and 36, any size.

## 🐝 PSO: the mutated particle-swarm optimiser
Plain PSO gets stuck in local valleys. This one adds falling inertia, time-varying pull, **Gaussian mutation**,
a greedy **Cauchy jump** of the best point, restarts when the swarm stalls, and a **Nelder–Mead polish** at the end.
No derivatives are needed, so it works on kinks, jumps and integrals inside formulas. What it is for:
* 🎯 **Optimise**: the lowest or highest value of any formula, with conditions (`x + y <= 10`, `2L + 2W = 100`).
  Examples include the cheapest **penstock diameter** (pipe cost vs. lost energy), the biggest box, and fences.
* 🧩 **Solve equations**: non-linear systems Newton can't start. "Find all" runs the swarm 8 times and steers each
  run away from solutions already found (Colebrook friction factor, circle meets parabola…).
* 📈 **Fit a curve**: fits *any* model, such as a stage-discharge **rating curve Q = a(h − h0)^b**, decay or a sine wave.
  Gives R², RMSE and a data-vs-model table.
* Save the answers as calculator variables with one tap.

## Building
Put this folder in its own GitHub repository. **Actions** tests the maths engine (`MathTest.kt`), builds
**YogiCalc.apk** and publishes it as Release `vNN`.
* Package `com.yogi.calc`, so it installs next to the other Yogi apps.
* Signed with `yogicalc.p12` (the same key as the others), so updates install over the old version.
* Kotlin, Android 5.0+. The only libraries are AndroidX core and appcompat; all the maths is in this repo.
