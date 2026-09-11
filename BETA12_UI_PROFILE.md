# 0.13.1-beta12 — Unified financial hero profile

The financial section now intentionally uses one visual layout profile for Classic and Arctic.

## Classic

Classic remains a distinct selectable theme and keeps its own Material palette and ClassicDecor tokens:
- teal/cold gradient;
- Classic content colors;
- Classic payment button colors;
- Classic surfaces and navigation accents.

Only the hero background/layout profile is aligned with Arctic so the legacy flame canvas cannot be mistaken for an extra divider.

## Geometry contract

The same hero component continues to own:
- status and subscriber header row;
- vertical split;
- subscriber/account/object section;
- full-width divider;
- Accrued / Paid / To pay metric row;
- explanatory text slot where applicable;
- full-width Pay button.

Theme code changes visual tokens, not business values. Debt/payable parsing from beta09 is unchanged.
