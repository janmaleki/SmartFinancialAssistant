# AGENTS.md

## Project Goal

This repository is a Kotlin Multiplatform Smart Financial Assistant.

The first MVP UI focuses on:

- Recording gold purchases and sales.
- Calculating real profit/loss after all fees.
- Comparing gold performance against a fixed-income benchmark.
- Presenting scenario-based analysis without giving direct investment advice.

The domain model must remain future-proof for multiple currencies and assets, even when the first UI flow starts with gold bought in Iranian Rial/Toman.

## Architecture Rules

- Keep shared business logic in Kotlin Multiplatform modules.
- Keep financial domain logic in the shared module under domain-oriented packages such as:
  - `domain/model`
  - `domain/repository`
  - `domain/usecase`
  - `domain/calculator`
  - `data/source`
  - `data/repository`
- Do not put financial calculation logic in Android, iOS, Compose UI, widgets, or platform-specific code.
- Platform-specific code should only handle UI, local platform wiring, permissions, storage drivers, and integration details.
- Follow clean architecture boundaries:
  - Models describe financial concepts.
  - Calculators perform pure deterministic calculations.
  - Use cases coordinate business operations.
  - Repositories hide persistence and remote data sources.
  - Data sources handle SQLDelight, APIs, files, or platform drivers.
- Prefer small classes with explicit responsibilities.
- Prefer pure functions for calculations.
- Use `kotlinx.serialization` for shared models that may be persisted, synced, or passed between platforms.
- Use coroutines and `Flow` for asynchronous streams such as transaction lists, benchmark updates, or portfolio summaries.
- Avoid hardcoded financial assumptions in UI. Rates, fee policies, benchmark assumptions, and tax assumptions must come from domain models, use cases, configuration, or user input.
- Keep user financial data out of logs, analytics, crash messages, and debug print statements.

## Financial Domain Rules

- Represent money as a strongly typed value object such as `Money(amountMinor, currency)`.
- Do not model money with Rial-only fields. Avoid names such as `amountRial`, `purchasePriceRial`, or `feeAmountRial` in shared domain models.
- Supported currency concepts must include:
  - `IRR_OLD`
  - `IRR_NEW`
  - `IRT_OLD`
  - `IRT_NEW`
  - `USD`
  - `EUR`
  - `USDT`
- Supported asset concepts must include:
  - physical gold
  - digital gold
  - XAUT / Tether Gold
  - gold fund unit
  - fiat cash
  - stablecoin
  - fixed income fund unit
- Exact asset quantities must not use `Double`.
- Use a decimal/scale-based type such as `DecimalAmount(unscaledValue, scale)` for exact quantities, rates, unit prices, exchange rates, and percentages where precision matters.
- Use explicit field names that describe financial meaning and units, for example `tradedQuantity`, `settlementMoney`, `unitPrice`, `fee`, `annualRate`, or `executionDate`.
- Transactions should separate:
  - traded asset quantity
  - settlement money
  - unit price
  - fees
  - platform
  - execution date
- Fees must support money amounts, percentages, and asset quantities.
- Buying assets must support settlement in IRR, Toman, USD, USDT, and other supported currencies as the model grows.
- Calculations comparing values across currencies must use an explicit valuation/reporting currency and exchange-rate context.
- Iranian currency redenomination conversion must not silently lose precision. If converting old Rial/Toman to new Rial/Toman leaves a remainder, use an explicit rounding policy or return a structured conversion result that exposes the remainder.

## Financial Calculation Rules

- Always account for fees in profit/loss calculations.
- Separate gross values from net values.
- Make calculation assumptions visible in result models where practical.
- Prefer returning structured result objects over plain numbers.
- Validate invalid inputs at the domain boundary:
  - zero or negative quantity
  - negative prices
  - negative fees
  - invalid date ranges
  - sell quantity greater than available holding
  - unsupported transaction type
- Partial sales must be handled explicitly. Do not assume a full position is sold unless the input says so.
- Date-based benchmark calculations must define how days are counted and whether rates are annualized, monthly, daily, simple, or compounded.
- Do not generate direct investment instructions such as "definitely buy" or "definitely sell".
- Use scenario wording such as "under these assumptions", "this scenario shows", or "compared with the selected benchmark".
- Always include risk notes and assumptions in user-facing analysis.

## Coding Style

- Kotlin first.
- Prefer immutable data classes.
- Prefer explicit names over abbreviations for financial fields.
- Prefer strongly typed domain value objects over primitive `Long`, `String`, or `Double` fields when the value has financial meaning.
- Keep calculators independent from Compose, Android, Koin, SQLDelight drivers, network clients, and clocks unless a dependency is intentionally injected.
- Inject time sources when current time affects behavior.
- Avoid global mutable state in shared domain code.
- Keep package names aligned with the Smart Financial Assistant domain, not the original PeopleInSpace sample.
- When replacing sample code, migrate gradually so the Android build remains working.

## Testing Rules

- Write unit tests for every financial calculator.
- Put shared calculator and use case tests under `common/src/commonTest`.
- Use `kotlin.test` for shared tests unless a platform-specific test is required.
- Calculator tests should cover:
  - normal purchase and sale
  - sale with fees
  - loss scenario
  - zero quantity
  - negative price
  - negative fee
  - fee charged as money
  - fee charged as percentage
  - fee charged as asset quantity
  - partial sale
  - sell quantity greater than holding
  - empty transaction list
  - date range edge cases
  - multi-currency valuation with explicit exchange-rate context
  - old/new Rial and Toman redenomination conversion with remainder handling
  - fixed-income benchmark comparison
- Prefer deterministic tests with fixed dates and explicit assumptions.
- Do not rely on live network data in unit tests.
- Use fake repositories or in-memory data sources for use case tests.
- Add regression tests for any calculation bug before or with the fix.
- Before large UI migration steps, verify the Android build with `./gradlew :app:assembleDebug` when practical.
- For shared financial logic, verify common tests with `./gradlew :common:allTests` when practical.

## Review Guidelines

- Prioritize calculation correctness, edge cases, data safety, and architecture boundaries.
- Check that UI code does not contain domain calculations.
- Check that shared domain code does not depend on platform APIs.
- Check that fees, quantities, dates, and benchmark rates are handled explicitly.
- Check that money fields use a typed money value with currency, not Rial-only primitive fields.
- Check that exact quantities, prices, and rates avoid `Double`.
- Check that multi-currency comparisons include valuation currency and exchange-rate context.
- Check that Iranian currency redenomination conversion exposes rounding or remainders.
- Check that result models distinguish gross profit/loss from net profit/loss.
- Check that user-facing financial analysis is scenario-based and includes assumptions.
- Check that direct investment advice is not generated.
- Check that user financial data is not logged.
- Check that migrations or schema changes preserve existing user data where applicable.
- Check that tests cover the main financial risks and edge cases.
- When reviewing sample-code removal, make sure Android still has a compiling entry point before deleting old screens or dependencies.
