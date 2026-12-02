#!/usr/bin/env bash
# Copy our heuristics and the progressive-bias MCTS player into a checkout of the TAG framework,
# and set up a tournament folder with our agent plus vanilla MCTS and RHEA opponents.
#
#   git clone https://github.com/GAIGResearch/TabletopGames.git
#   ./scripts/install_into_tag.sh TabletopGames
set -euo pipefail

TAG="${1:?usage: install_into_tag.sh <path to TabletopGames checkout>}"
HERE="$(cd "$(dirname "$0")/.." && pwd)"

[ -d "$TAG/src/main/java/games/sushigo" ] || { echo "Not a TAG checkout: $TAG" >&2; exit 1; }

cp "$HERE"/src/main/java/games/sushigo/*.java "$TAG/src/main/java/games/sushigo/"
mkdir -p "$TAG/src/main/java/players/basicMCTSbias"
cp "$HERE"/src/main/java/players/basicMCTSbias/*.java "$TAG/src/main/java/players/basicMCTSbias/"

mkdir -p "$TAG/tournament/sushigo"
cp "$HERE"/config/*.json "$TAG/tournament/sushigo/"

echo "Installed. Agents in $TAG/tournament/sushigo:"
ls "$TAG/tournament/sushigo"
