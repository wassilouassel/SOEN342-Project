# Submission artifacts

This directory contains the current Iteration 3 artifacts. Earlier revisions are available in Git history. Diagrams are published as PNGs, with PDFs where available.

## Analysis — whole system

- Use-case diagram ([PNG](use-cases/use-case-diagram.png), [PDF](use-cases/use-case-diagram.pdf))
- [Fully dressed use cases](fully-dressed-use-cases.md)
- [System operation list and contracts](system-operations-and-contracts.md)
- Domain model ([PNG](models/domain-model.png), [zoomable PDF](models/domain-model.pdf)) and [OCL constraints](models/constraints.ocl)
- SQLite ER diagram ([PNG](models/system-data-model.png), [PDF](models/system-data-model.pdf)) — regenerated from the [SQLite schema](../database/README.md), based on Wassil Ouassel’s original ERD (`7f6d1d3`). The revised ERD and OCL require exactly one referral target: a specialty or a professional.

### System sequence diagrams (SSDs)

| # | Workflow | Rendered diagram |
|---|---|---|
| 1 | Request appointment | [PNG](ssd/01-request-appointment.png) · [PDF](ssd/01-request-appointment.pdf) |
| 2 | Register arrival | [PNG](ssd/02-register-arrival.png) · [PDF](ssd/02-register-arrival.pdf) |
| 3 | Record consultation with additional notes and optional follow-up | [PNG](ssd/03-record-consultation.png) · [PDF](ssd/03-record-consultation.pdf) |
| 4 | Join and manage the waiting list | [PNG](ssd/04-manage-waiting-list.png) · [PDF](ssd/04-manage-waiting-list.pdf) |
| 5 | Cancel and offer the available appointment | [PNG](ssd/05-cancel-and-offer.png) · [PDF](ssd/05-cancel-and-offer.pdf) |
| 6 | Make availability | [PNG](ssd/06-make-availability.png) · [PDF](ssd/06-make-availability.pdf) |
| 7 | Import and export availability CSV | [PNG](ssd/07-import-export-availability.png) · [PDF](ssd/07-import-export-availability.pdf) |

## Design and integration

- Java class diagram ([PNG](models/class-diagram.png), [PDF](models/class-diagram.pdf))
- [Interaction 1: request appointment](interactions/01-request-appointment.png)
- [Interaction 2: register arrival](interactions/02-register-arrival.png)
- [Interaction 3: record consultation](interactions/03-record-consultation.png)
- Interaction 4: export appointments to iCalendar ([PNG](interactions/04-export-appointments-to-ical.png), [PDF](interactions/04-export-appointments-to-ical.pdf))

The SSDs show what actors ask of the system. The interaction diagrams show internal calls. The first three start at `ClinicSystem`; the iCalendar example includes the presentation layer as required in Iteration 3. The Java class diagram uses parameter types and distinguishes planned integration from runnable code.

SQLite can be tested independently. The Java SQLite adapter and iCalendar export gateway are integration designs, not wired into the CLI. The relational model also covers less than the conceptual domain model; see the [database notes](../database/README.md) for storage gaps. Payment, invoice, and structured prescription tracking are out of scope for Iteration 3.
