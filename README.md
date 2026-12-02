# Sushi Go! AI: Monte Carlo Tree Search vs Rolling Horizon Evolution

A team project by Lazaros Avgeridis, Paraskevas Vogiatzopoulos and Siddharth Narayanan.

We compared two game-playing search algorithms on the card game Sushi Go! and built a heuristic-guided MCTS agent. That agent won 50% of 3-player games against vanilla MCTS (31%) and RHEA (19%), over 600 games.

![3-player win rates as heuristic guidance is added](assets/three_player_guidance.png)

## Why we built this
Two families of algorithms dominate forward-planning game AI:
- **Monte Carlo Tree Search (MCTS):** grows a search tree and replans at every move.
- **Rolling Horizon Evolutionary Algorithm (RHEA):** evolves whole sequences of moves.

Sushi Go! is a good stress test for both: it is simple to simulate but has hidden hands, simultaneous moves and set-collection payoffs that depend on player count. We wanted to know when each algorithm wins, and whether domain knowledge helps. We built this during our MSc in AI using the open-source [TAG Tabletop Games Framework](https://github.com/GAIGResearch/TabletopGames).

## What we did
- **Fair comparison:** every agent gets the same budget of 2,000 forward-model calls per decision. Each condition is a 600-game tournament, so a win rate has a standard error of about ±0.02.
- **Baselines:** ran vanilla MCTS against RHEA at 2, 3 and 4 players, with a one-step-lookahead agent (OSLA) in multiplayer games.
- **Tuning RHEA:** tuned horizon, population size, crossover, selection and mutation. Then we seeded RHEA's starting population with short MCTS runs.
- **Three heuristics** that score a Sushi Go state:
  - **Rule-based:** fast hand-tuned bonuses and penalties for set progress (Tempura pairs, Sashimi triples, Dumplings, Wasabi with Nigiri).
  - **Probabilistic:** hands are passed in a known order, so the next hands we see hold known cards. It computes the chance of drawing each card type (hypergeometric) and of completing each set over several picks (Poisson-binomial). It then adds the expected value of each set to the score.
  - **Hybrid (phase-aware):** rule-based when the hand holds 8 or more cards, probabilistic at 4 or fewer, a linear blend in between. Early in a round the cheap signal is robust; late in a round the precise one decides set completions.
- **Progressive bias:** added to MCTS selection. Each new node is scored once by the hybrid heuristic, and `1.5 * h / (1 + visits)` is added to its UCB value. The heuristic steers the first visits and fades as real rollout statistics build up.
- We also tried an opponent-denial term that penalised states leaving rivals close to a big set. It underperformed: it double-counted with rollouts and was very sensitive to its weight. We replaced it with the self-value hybrid above.

## Results
Win rates from 600-game tournaments, one batch per condition (standard error about ±0.02). Values marked ≈ were reported as approximate.

**Vanilla agents**

| Players | MCTS | RHEA | OSLA |
|---|---|---|---|
| 2 | **0.80** | 0.20 | |
| 3 | **0.55** | 0.45 | 0.00 |
| 4 (two MCTS agents) | ≈ 0.30 each | **≈ 0.45** | 0.00 |

**RHEA tuning (2 players, against MCTS).** These changes were applied one after another:
- vanilla: 0.20
- horizon 15: 0.24
- prefix-preserving crossover: 0.26
- rank selection: 0.27
- shift-left buffer: 0.28
- population seeded with 500 short MCTS rollouts: **0.46**

**Heuristic guidance for MCTS**

| MCTS variant | 2 players: variant vs vanilla MCTS | 3 players: variant / vanilla MCTS / RHEA |
|---|---|---|
| + single heuristic (any of the three) | ≈ 0.35 vs 0.65 | ≈ 0.40 / 0.30 / 0.20 |
| + hybrid heuristic | 0.50 vs 0.50 | 0.45 / 0.30 / 0.25 |
| + hybrid + progressive bias | **0.55** vs 0.45 | **0.50** / 0.31 / 0.19 |

**What this shows**
- **Player count matters.** MCTS dominates head to head, where replanning against one opponent pays off. RHEA's population sampling copes better as more players add noise, and it leads at 4 players.
- **Tuning RHEA's operators barely helps.** The one large gain came from transferring knowledge: seeding the population with MCTS runs.
- **Every single heuristic had the same effect.** It helped MCTS at 3 players but hurt it head to head. The phase-aware hybrid removed the 2-player loss, and progressive bias added a further gain at both player counts.
- **The 2-player gain is modest.** 0.55 is about 2.5 standard errors above an even split.
- **Limitations:**
  - Each number is one 600-game batch, not repeated across seeds.
  - The heuristics were designed for 3 players.
  - All agents used one fixed compute budget.

## Tech stack
Java 17, TAG Tabletop Games Framework, Maven

## How to run
This repository holds our agent code only. It installs into a checkout of TAG.
```bash
git clone https://github.com/GAIGResearch/TabletopGames.git
git clone https://github.com/Sidnaray9/sushigo-mcts-vs-rhea.git
./sushigo-mcts-vs-rhea/scripts/install_into_tag.sh TabletopGames
cd TabletopGames
mvn compile
```
Then run TAG's tournament runner, `evaluation.RunGames` (from your IDE, or with Maven), with:
```
game=SushiGo nPlayers=3 playerDirectory=tournament/sushigo matchups=600
```
The install script puts three agents in `tournament/sushigo/`: our MCTS with the hybrid heuristic and progressive bias, plus vanilla MCTS and vanilla RHEA, all on the same 2,000-call budget. The two vanilla configurations follow TAG's defaults with our budget; the exact opponent settings of each original batch were not kept, so a re-run will not match the tables exactly.

## Project structure
```
src/main/java/games/sushigo/
  SushiGoRuleBasedHeuristic.java       rule-based state evaluation
  SushiGoProbabilisticHeuristic.java   expected-value evaluation (hypergeometric + Poisson-binomial)
  SushiGoHybridHeuristic.java          hand-size blend of the two
src/main/java/players/basicMCTSbias/   TAG's basic MCTS with progressive bias added (see file headers)
config/                                agent JSON files for TAG tournaments
scripts/install_into_tag.sh            copies the code and configs into a TAG checkout
results/win_rates_from_report.json     the numbers in the tables above
```
The code for the RHEA extensions (MCTS seeding, prefix-preserving crossover, shift-left buffer) and for the opponent-denial heuristic is not part of this repository.

## What we'd do next
- Repeat every condition over several seeds and report mean ± std, so small differences such as 0.55 vs 0.45 can be judged properly.
- Compare budget types (time-based, adaptive) rather than one fixed number of forward-model calls, since player count alone flipped the outcome.
- Learn the state evaluation from self-play data instead of hand-crafting it, and try an MCTS-RHEA hybrid planner.

## Acknowledgements
- **[TAG Tabletop Games Framework](https://github.com/GAIGResearch/TabletopGames)** (MIT License): game engine, forward model and tournament runner. Our MCTS player is adapted from its `basicMCTS`; see `THIRD_PARTY_NOTICES.md`.
- **Sushi Go!** was designed by Phil Walker-Harding.
- **Methods from:**
  - Browne et al., "A Survey of Monte Carlo Tree Search Methods" (2012).
  - Chaslot et al., "Progressive Strategies for Monte-Carlo Tree Search" (2008).
  - Perez et al., "Rolling Horizon Evolution versus Tree Search for Navigation in Single-Player Real-Time Games" (2013).
  - Gaina, Lucas and Perez-Liebana, "Rolling Horizon Evolution Enhancements in General Video Game Playing" (2017).
  - Cowling, Powley and Whitehouse, "Information Set Monte Carlo Tree Search" (2012).

## License
MIT

---
Built by Sid Narayanan · [LinkedIn](https://www.linkedin.com/in/siddharth-narayanan-19b86722a/) · [GitHub](https://github.com/Sidnaray9)
