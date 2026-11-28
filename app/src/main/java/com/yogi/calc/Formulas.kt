package com.yogi.calc

/**
 * A formula you can solve for ANY of its letters: fill in what you know, leave one empty.
 * [vars] maps each letter to what it means (with its unit).
 */
class Formula(val group: String, val icon: String, val title: String, val equation: String, val vars: List<Pair<String, String>>)

object Formulas {
    val ALL = listOf(
        // ---- water & hydropower
        Formula("Water & hydropower", "⚡", "Hydropower output", "P = 9.81*Q*H*eta",
            listOf("P" to "Power (kW)", "Q" to "Flow (m³/s)", "H" to "Net head (m)", "eta" to "Overall efficiency (0–1)")),
        Formula("Water & hydropower", "🔋", "Yearly energy", "E = P*8760*CF/1000",
            listOf("E" to "Energy (MWh/year)", "P" to "Installed power (kW)", "CF" to "Plant/capacity factor (0–1)")),
        Formula("Water & hydropower", "🚰", "Continuity (flow)", "Q = A*V",
            listOf("Q" to "Flow (m³/s)", "A" to "Area (m²)", "V" to "Velocity (m/s)")),
        Formula("Water & hydropower", "🌊", "Manning's equation", "Q = (1/n)*A*R^(2/3)*S^(1/2)",
            listOf("Q" to "Flow (m³/s)", "n" to "Manning roughness", "A" to "Flow area (m²)", "R" to "Hydraulic radius (m)", "S" to "Bed slope (m/m)")),
        Formula("Water & hydropower", "🧵", "Darcy–Weisbach head loss", "hf = f*(L/D)*V^2/(2*9.81)",
            listOf("hf" to "Head loss (m)", "f" to "Friction factor", "L" to "Pipe length (m)", "D" to "Diameter (m)", "V" to "Velocity (m/s)")),
        Formula("Water & hydropower", "🔨", "Water hammer (Joukowsky)", "dH = a*dV/9.81",
            listOf("dH" to "Pressure rise (m of water)", "a" to "Wave speed (m/s)", "dV" to "Velocity change (m/s)")),
        Formula("Water & hydropower", "📏", "Sharp-crested weir (Francis)", "Q = 1.84*L*H^1.5",
            listOf("Q" to "Flow (m³/s)", "L" to "Crest length (m)", "H" to "Head over crest (m)")),
        Formula("Water & hydropower", "🕳️", "Orifice flow", "Q = Cd*A*sqrt(2*9.81*H)",
            listOf("Q" to "Flow (m³/s)", "Cd" to "Discharge coefficient (≈0.62)", "A" to "Orifice area (m²)", "H" to "Head (m)")),
        Formula("Water & hydropower", "🌀", "Reynolds number", "Re = V*D/nu",
            listOf("Re" to "Reynolds number", "V" to "Velocity (m/s)", "D" to "Diameter (m)", "nu" to "Kinematic viscosity (m²/s, water ≈ 1e-6)")),
        Formula("Water & hydropower", "🧱", "Hydrostatic pressure", "p = 1000*9.81*h/1000",
            listOf("p" to "Pressure (kPa)", "h" to "Depth (m)")),

        // ---- money
        Formula("Money", "🏦", "Loan EMI (monthly)", "E = P*(R/1200)*(1+R/1200)^N/((1+R/1200)^N - 1)",
            listOf("E" to "Monthly instalment (Rs)", "P" to "Loan amount (Rs)", "R" to "Interest rate (% per year)", "N" to "Number of months")),
        Formula("Money", "📈", "Compound interest", "A = P*(1 + R/(100*k))^(k*T)",
            listOf("A" to "Final amount", "P" to "Starting amount", "R" to "Rate (% per year)", "k" to "Compounds per year (1, 4, 12)", "T" to "Years")),
        Formula("Money", "💵", "Simple interest", "I = P*T*R/100",
            listOf("I" to "Interest", "P" to "Principal", "T" to "Years", "R" to "Rate (% per year)")),
        Formula("Money", "🏷️", "Discount", "F = P*(1 - D/100)",
            listOf("F" to "Price after discount", "P" to "Original price", "D" to "Discount (%)")),
        Formula("Money", "🧾", "Price with VAT/tax", "F = P*(1 + V/100)",
            listOf("F" to "Price with tax", "P" to "Price before tax", "V" to "Tax rate (%, Nepal VAT 13)")),
        Formula("Money", "📊", "Percentage change", "C = (N - O)/O*100",
            listOf("C" to "Change (%)", "N" to "New value", "O" to "Old value")),
        Formula("Money", "🌱", "Monthly saving goal (SIP)", "F = M*((1+R/1200)^N - 1)/(R/1200)*(1+R/1200)",
            listOf("F" to "Future value", "M" to "Monthly saving", "R" to "Return (% per year)", "N" to "Months")),

        // ---- shapes
        Formula("Shapes", "⚪", "Circle area", "A = pi*r^2", listOf("A" to "Area", "r" to "Radius")),
        Formula("Shapes", "⭕", "Circle circumference", "C = 2*pi*r", listOf("C" to "Circumference", "r" to "Radius")),
        Formula("Shapes", "📐", "Pythagoras", "c^2 = a^2 + b^2", listOf("c" to "Hypotenuse", "a" to "Side a", "b" to "Side b")),
        Formula("Shapes", "🔺", "Triangle area (Heron)", "A = sqrt(((a+b+c)/2)*((a+b+c)/2-a)*((a+b+c)/2-b)*((a+b+c)/2-c))",
            listOf("A" to "Area", "a" to "Side a", "b" to "Side b", "c" to "Side c")),
        Formula("Shapes", "🌐", "Sphere volume", "V = 4/3*pi*r^3", listOf("V" to "Volume", "r" to "Radius")),
        Formula("Shapes", "🥫", "Cylinder volume", "V = pi*r^2*h", listOf("V" to "Volume", "r" to "Radius", "h" to "Height")),
        Formula("Shapes", "🍦", "Cone volume", "V = pi*r^2*h/3", listOf("V" to "Volume", "r" to "Radius", "h" to "Height")),
        Formula("Shapes", "🛞", "Pipe/circle area from diameter", "A = pi*D^2/4", listOf("A" to "Area", "D" to "Diameter")),

        // ---- physics
        Formula("Physics", "🏃", "Speed, distance, time", "d = v*t", listOf("d" to "Distance", "v" to "Speed", "t" to "Time")),
        Formula("Physics", "🚗", "Motion: v = u + at", "v = u + a*t",
            listOf("v" to "Final speed (m/s)", "u" to "Start speed (m/s)", "a" to "Acceleration (m/s²)", "t" to "Time (s)")),
        Formula("Physics", "🛣️", "Motion: s = ut + ½at²", "s = u*t + 0.5*a*t^2",
            listOf("s" to "Distance (m)", "u" to "Start speed (m/s)", "a" to "Acceleration (m/s²)", "t" to "Time (s)")),
        Formula("Physics", "🎯", "Projectile range", "R = v^2*sin(2*th*pi/180)/9.81",
            listOf("R" to "Range (m)", "v" to "Launch speed (m/s)", "th" to "Angle (degrees)")),
        Formula("Physics", "🔥", "Kinetic energy", "E = 0.5*m*v^2", listOf("E" to "Energy (J)", "m" to "Mass (kg)", "v" to "Speed (m/s)")),
        Formula("Physics", "⛰️", "Potential energy", "E = m*9.81*h", listOf("E" to "Energy (J)", "m" to "Mass (kg)", "h" to "Height (m)")),
        Formula("Physics", "💡", "Ohm's law", "V = I*R", listOf("V" to "Voltage (V)", "I" to "Current (A)", "R" to "Resistance (Ω)")),
        Formula("Physics", "🔌", "Electric power", "P = V*I", listOf("P" to "Power (W)", "V" to "Voltage (V)", "I" to "Current (A)")),
        Formula("Physics", "🔆", "3-phase power", "P = sqrt(3)*V*I*pf/1000",
            listOf("P" to "Power (kW)", "V" to "Line voltage (V)", "I" to "Current (A)", "pf" to "Power factor")),
        Formula("Physics", "🎈", "Ideal gas", "p*V = n*8.314*T",
            listOf("p" to "Pressure (Pa)", "V" to "Volume (m³)", "n" to "Amount (mol)", "T" to "Temperature (K)")),
        Formula("Physics", "🪐", "Gravity between masses", "F = 6.674E-11*m1*m2/r^2",
            listOf("F" to "Force (N)", "m1" to "Mass 1 (kg)", "m2" to "Mass 2 (kg)", "r" to "Distance (m)")),

        // ---- health & daily
        Formula("Health & daily", "⚖️", "Body mass index", "B = W/(H/100)^2",
            listOf("B" to "BMI", "W" to "Weight (kg)", "H" to "Height (cm)")),
        Formula("Health & daily", "⛽", "Trip fuel cost", "C = D/K*P",
            listOf("C" to "Cost (Rs)", "D" to "Distance (km)", "K" to "Mileage (km/L)", "P" to "Fuel price (Rs/L)")),
        Formula("Health & daily", "💡", "Electricity bill (simple)", "B = W*h*d/1000*r",
            listOf("B" to "Bill (Rs)", "W" to "Appliance power (W)", "h" to "Hours per day", "d" to "Days", "r" to "Rate (Rs/unit)"))
    )
}
