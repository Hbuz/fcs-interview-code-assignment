# Case Study Scenarios to discuss

> The answers below stay at a high level, as the instructions ask. Each one covers the main
> challenges, how I would approach them, and the questions I would ask before fixing the scope.
> Where a point links back to the code assignment (warehouse replacement, the legacy store sync,
> fulfilment assignments), it says so.

## Scenario 1: Cost Allocation and Tracking
**Situation**: The company needs to track and allocate costs accurately across different Warehouses and Stores. The costs include labor, inventory, transportation, and overhead expenses.

**Task**: Discuss the challenges in accurately tracking and allocating costs in a fulfillment environment. Think about what are important considerations for this, what are previous experiences that you have you could related to this problem and elaborate some questions and considerations

**Questions you may have and considerations:**

**Challenges**
- **Shared costs.** Few costs belong to one warehouse or one store. A truck route serves several stores, a shift picks orders for many of them, rent and management are overhead. The allocation key (orders, picks, pallets, m³, km, hours) decides what each store "costs", and a poor key gives misleading profitability figures.
- **Different sources, granularity and timing.** Labour comes from time and attendance or payroll, transport from carrier invoices that can arrive weeks late, inventory from the WMS, overhead from the general ledger. They have to be joined on common dimensions (business unit, store, product, period) and reconciled, including accruals for costs that are known but not yet invoiced.
- **Master data that changes over time.** Warehouses are replaced (the same business unit code now points to a new facility), stores open and close, and allocation rates change. Without effective dating, history silently changes meaning.
- **Trust and explainability.** If a store manager cannot see why they were charged an amount, the numbers will not be used. Every allocated figure must trace back to its source records and the rule that was applied.

**How I would approach it**
- Agree the cost model with Finance first: direct versus indirect costs, which allocation keys, and at what granularity. Prefer activity-based keys (cost per pick, per pallet moved, per drop) for operational decisions.
- Record costs as an **append-only, ledger-style** set of entries: never update a booked cost, correct it with a reversing entry. This keeps the full audit trail and allows "as reported then" and "as corrected now" views. My experience with ledger-style systems (double-entry bookkeeping, idempotent posting, reconciliation) applies directly here.
- Tag every entry with stable dimensions: business unit code **and** physical warehouse id (see Scenario 5), store, product category, cost type, period and source document.
- Reconcile totals with the general ledger every period, automatically, and treat differences as alerts rather than surprises at month end.

**Questions I would ask**
- What decisions should this support: store profitability, pricing, chargebacks to stores, network design? The purpose drives the granularity.
- Which systems are the source of truth for each cost type, and how fast and how complete is their data?
- How does Finance allocate shared costs today, and are those rules accepted by operations?
- How quickly are figures needed (daily operational view or monthly close)? Can closed periods be restated?
- Which audit or compliance rules apply (statutory retention, internal controls)?

## Scenario 2: Cost Optimization Strategies
**Situation**: The company wants to identify and implement cost optimization strategies for its fulfillment operations. The goal is to reduce overall costs without compromising service quality.

**Task**: Discuss potential cost optimization strategies for fulfillment operations and expected outcomes from that. How would you identify, prioritize and implement these strategies?

**Questions you may have and considerations:**

**Candidate strategies (and the outcome to expect)**
- **Network and assignment optimisation:** which warehouse fulfils which products for which stores, and whether every warehouse is still needed. *Outcome:* shorter transport, fewer split shipments, better use of capacity. The fulfilment-assignment rules in this code base (max 3 warehouses per store, max 2 per product per store) are exactly the kind of constraint such an optimisation must respect.
- **Capacity utilisation:** the system already knows capacity and stock per warehouse and location. Under-used warehouses are candidates for consolidation, over-used ones for replacement with a larger facility. *Outcome:* lower fixed cost per unit stored.
- **Inventory optimisation:** ABC classification, safety stock tuned to demand variability, fewer slow movers. *Outcome:* lower holding cost and less obsolete stock, without more stock-outs.
- **Labour productivity:** slotting fast movers close to dispatch, batch and zone picking, staffing driven by the volume forecast. *Outcome:* lower cost per order line and less overtime.
- **Transport:** consolidating deliveries, higher load factor, route optimisation, carrier mix and contract renegotiation based on actual data.
- **Automation:** only where volume and payback justify it, after process waste has been removed.

**Identify, prioritise, implement**
1. **Baseline first.** Agree on KPIs: cost per order, unit or pallet; capacity utilisation; inventory turns; on-time-in-full (OTIF); fill rate. Measure the current state; this depends on Scenario 1.
2. **Find the biggest levers** with a Pareto analysis of cost drivers per warehouse and store, and benchmarks between comparable sites.
3. **Prioritise** on an impact × effort × risk matrix, with service quality as a **hard guardrail**: an initiative that saves cost but lowers OTIF or lengthens lead times is rejected or redesigned. Favour reversible changes and quick wins to build trust.
4. **Pilot, measure, scale.** Try one warehouse or region, compare against a control group or a clean before/after period, then roll out what works. Track the savings in the same cost model so they are not counted twice.
5. **Watch for sub-optimisation:** cheaper transport that causes stock-outs, or less stock that drives up emergency shipments.

**Questions I would ask**
- What is the current cost breakdown, and which service levels must not drop (OTIF, delivery windows)?
- Is there an investment budget, and what payback period is expected?
- What constraints exist: carrier and lease contracts, labour agreements, store opening hours?
- Who owns each lever (operations, procurement, finance), and who signs off on trade-offs?

## Scenario 3: Integration with Financial Systems
**Situation**: The Cost Control Tool needs to integrate with existing financial systems to ensure accurate and timely cost data. The integration should support real-time data synchronization and reporting.

**Task**: Discuss the importance of integrating the Cost Control Tool with financial systems. What benefits the company would have from that and how would you ensure seamless integration and data synchronization?

**Questions you may have and considerations:**

**Why it matters (benefits)**
- **One version of the truth:** operational cost views and the general ledger agree, so time goes into decisions instead of reconciling spreadsheets.
- **Timeliness:** overspend is visible within days, not after month-end close.
- **Less manual work and fewer errors:** no re-keying, and accruals and chargebacks are automated.
- **Auditability and compliance:** every figure traces back to a source document.
- It provides the actuals that budgeting and forecasting (Scenario 4) are measured against.

**How to make it reliable**
- **Ownership and mapping first:** decide who masters cost centres, chart of accounts, business unit codes, stores and products, and keep explicit, versioned mappings (for example warehouse business unit ↔ cost centre, cost type ↔ GL account).
- **Choose the pattern per flow:** event-driven (message broker) where low latency matters; scheduled batch or files where the ERP only supports that. "Real-time" should be agreed per use case: operational dashboards may need minutes, the ledger rarely does.
- **Never lose or duplicate data:** a transactional outbox so events are published only for committed data, at-least-once delivery, idempotent consumers (deduplication keys), retries with back-off and a dead-letter queue with alerting. This is the same problem as task 2 of the code assignment: there the legacy store manager is called only after the database commit (a CDI `AFTER_SUCCESS` observer). The outbox is the next step, adding guaranteed delivery when the downstream system is down.
- **Reconciliation as a feature:** automated control totals per period and account between both sides, with differences raised as incidents.
- **Respect the accounting calendar:** closed periods are immutable, so late corrections are booked in the open period. Handle currencies and FX rates explicitly.
- **Run it like a product:** versioned contracts or a schema registry, monitoring (lag, error rate, last successful sync), least-privilege credentials, and handling of personal data (payroll).

**Questions I would ask**
- Which financial systems and versions are involved (ERP, GL, AP, payroll), and which APIs or export options do they offer?
- One-way or two-way synchronisation? Which system wins on conflict?
- What latency does each consumer actually need, and what volumes are expected?
- How does period close work, and who signs off on reconciliation differences?
- Which security, audit and data residency rules apply?

## Scenario 4: Budgeting and Forecasting
**Situation**: The company needs to develop budgeting and forecasting capabilities for its fulfillment operations. The goal is to predict future costs and allocate resources effectively.

**Task**: Discuss the importance of budgeting and forecasting in fulfillment operations and what would you take into account designing a system to support accurate budgeting and forecasting?

**Questions you may have and considerations:**

**Why it matters**
- Fulfilment costs are driven by volume and are seasonal. Without a forecast, labour, capacity and transport are either over-provisioned (wasted money) or under-provisioned (missed service levels at peak).
- A budget turns strategy into targets per warehouse and store and makes deviations visible early, while they can still be corrected.
- Forecasts support contract negotiations (carriers, temporary labour) and investment cases (new or replacement warehouses).

**Design considerations**
- **Driver-based models:** forecast the operational drivers (orders, units, pallets, store deliveries) and multiply by unit cost rates. That keeps the forecast explainable ("volume +8%, labour rate +3%") and lets operations and finance discuss the same numbers. Statistical or ML forecasting can improve the volume forecast, but the cost model should stay transparent.
- **Seasonality and events:** peaks, promotions, holidays, new store openings, warehouse replacements.
- **Hierarchy and granularity:** warehouse/business unit → location/region → company, by week or month, with consistent roll-ups.
- **Versions and scenarios:** annual budget, rolling forecast and what-if scenarios stored as immutable, comparable snapshots ("forecast as of March").
- **Actuals feed and variance analysis:** actuals from the financial integration (Scenario 3); variances split into volume, rate and efficiency effects, so the right person acts on them.
- **Measure forecast accuracy** (for example MAPE per cost type) and feed it back into the models.
- **Master-data continuity:** a replaced warehouse should keep its business unit history as a baseline, adjusted for the new capacity (Scenario 5). A brand-new warehouse needs an analogue or a bottom-up estimate instead.
- **Workflow:** owners, approvals, comments on assumptions, and an audit trail of who changed what.

**Questions I would ask**
- What is the planning cycle (annual budget, quarterly re-forecast, rolling 12 months)?
- At which level do budgets get approved and owned?
- What do they use today (often spreadsheets), and what accuracy is good enough?
- Which external drivers must be modelled (wage agreements, fuel, inflation, energy)?

## Scenario 5: Cost Control in Warehouse Replacement
**Situation**: The company is planning to replace an existing Warehouse with a new one. The new Warehouse will reuse the Business Unit Code of the old Warehouse. The old Warehouse will be archived, but its cost history must be preserved.

**Task**: Discuss the cost control aspects of replacing a Warehouse. Why is it important to preserve cost history and how this relates to keeping the new Warehouse operation within budget?

**Questions you may have and considerations:**

**Why preserve the cost history**
- **It is the baseline.** The new warehouse's budget is best derived from what the business unit actually cost (labour per unit, transport per drop, overhead), adjusted for the differences of the new facility (for example capacity 50 → 80). Without history the budget is a guess.
- **It validates the business case.** A replacement is justified by expected savings or growth. Only a like-for-like comparison of old versus new shows whether those benefits materialise.
- **Audit, tax and accounting:** financial records must be retained for statutory periods, and the old facility can still carry costs after archiving (lease run-off, depreciation or write-off, decommissioning, dilapidations).
- **Trend continuity:** reports per business unit should continue without a break, while per-facility reports must still separate old from new.

**How this maps to the implementation**
- Replacement archives the old warehouse row (`archivedAt`) rather than deleting it, and creates a new row with the **same business unit code**. History is preserved, and both views are possible:
  - per **business unit code**: one continuous series across the replacement;
  - per **physical warehouse** (row id): old and new facility compared side by side.

  Cost records should therefore carry both identifiers.
- Replacement requires the new warehouse to take over **exactly the stock** of the old one and to have the capacity for it. On the inventory side this means no stock (and no inventory value) disappears on paper during the switch.
- Fulfilment assignments (bonus task) reference the business unit code, so the new warehouse inherits the old one's store and product commitments. Cost allocation to stores therefore continues without remapping.

**Keeping the new warehouse within budget**
- Separate **one-off transition costs** (moving stock, set-up, double running, decommissioning) from **run-rate costs**, so that the first months do not distort the run-rate baseline, and track the transition as a project with its own budget.
- Plan for a **ramp-up curve** (productivity is lower in the first weeks) instead of expecting steady-state costs from day one.
- Monitor budget against actuals weekly during the transition, with agreed thresholds and owners, and review the business case after 3, 6 and 12 months.

**Questions I would ask**
- Will both warehouses operate in parallel for a while, and how are the double-running costs budgeted?
- Should historical costs be reported under the business unit (continuity), per facility, or both?
- What happens to the old site's lease, assets and staff, and who owns those costs after archiving?
- How long must cost history be retained, and who may access it?
- Who approves the replacement budget, and what variance triggers escalation?

## Instructions for Candidates
Before starting the case study, read the [BRIEFING.md](BRIEFING.md) to quickly understand the domain, entities, business rules, and other relevant details.

**Analyze the Scenarios**: Carefully analyze each scenario and consider the tasks provided. To make informed decisions about the project's scope and ensure valuable outcomes, what key information would you seek to gather before defining the boundaries of the work? Your goal is to bridge technical aspects with business value, bringing a high level discussion; no need to deep dive.

### Key information to gather before defining the scope

1. **Decisions and users:** which decisions the Cost Control Tool must support (pricing, network design, chargebacks, budgeting) and who uses it (finance, warehouse managers, store managers). This defines granularity, latency and the user experience.
2. **Sources of truth and data quality:** for each cost type, which system owns it, how complete and timely its data is, and how master data (business unit codes, cost centres, stores) is governed.
3. **Finance rules:** allocation methods, the accounting calendar and period close, currencies, and audit and compliance requirements.
4. **Non-functional needs:** what "real-time" means per use case, data volumes, retention, security and privacy (payroll data).
5. **Success criteria:** which KPIs should move and by how much (for example reconciliation effort, forecast accuracy, cost per order), so the first release can be scoped as the smallest increment that shows measurable value, typically one cost type for one region, end to end, before scaling out.
