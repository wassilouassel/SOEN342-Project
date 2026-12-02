# SOEN342-Project

SOEN 342 Software Engineering Project — Appointment Tracking System.

## Team Credentials

| Name | Student ID |
|---|---|
| armin mohebbipou | 40243251 |
| wassil ouassel | 40320013 |
| Mostafa Maraie | 40261020 |

## Iteration 3

- **[SQLite database](database/README.md):** schema based on Wassil Ouassel’s Iteration 3 work. The [revised ER diagram](artifacts/models/system-data-model.png) and [OCL constraints](artifacts/models/constraints.ocl) show the exclusive referral-target rule.
- **[Artifact index](artifacts/README.md):** current rendered diagrams, use cases, and operation contracts. Diagrams are included as rendered PNGs and PDFs.
- **[Java prototype](prototype/README.md):** independently runnable. The SQLite schema is tested separately; the Java SQLite adapter and iCalendar gateway shown in the design are not connected to the CLI.

Follow the [run instructions](prototype/README.md#run) with JDK 17 or later. The prototype starts empty and keeps its state in memory. Use synthetic patient data only.
