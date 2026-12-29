# Host shortcuts (ADR 0018): everything runs in the dev container.
DC := scripts/dc
export HOST_UID := $(shell id -u)
export HOST_GID := $(shell id -g)
HOOK := $(shell git rev-parse --git-common-dir)/hooks/pre-push

.PHONY: check qa test stress shell server viz down down-idle prune-worktrees image preflight hooks stage-pr stage-prototype test-scripts
check: ; $(DC) ./gradlew check
qa:    ; $(DC) ./gradlew qa
test:  ; $(DC) ./gradlew test
# How many units the server holds: make stress [UNITS=200,500,1000 | SCENARIO=stress-highlands] [RENDERER=placeholder] [VIEWER=melee] (docs/tooling.md §Stress test).
stress: ; $(DC) ./gradlew :apps:server:stressTest $(if $(UNITS),-Pfortlisa.stress.units=$(UNITS)) $(if $(SCENARIO),-Pfortlisa.stress.scenario=$(SCENARIO)) $(if $(RENDERER),-Pfortlisa.stress.renderer=$(RENDERER)) $(if $(VIEWER),-Pfortlisa.stress.viewer=$(VIEWER))
shell: ; $(DC) bash
server: ; GRADLE_ARGS="$(ARGS)" docker compose --profile server up server
viz:   ; docker compose --profile viz up viz
down:  ; docker compose --profile server --profile viz down
# Stops the dev container of every worktree unused for MINUTES (default 30): see scripts/down-idle.
down-idle: ; scripts/down-idle $(MINUTES)
# Removes the containers, network and cache volumes of deleted worktrees (DRY_RUN=1 lists them): see scripts/prune-worktrees.
prune-worktrees: ; DRY_RUN="$(DRY_RUN)" scripts/prune-worktrees
image: ; docker compose build dev
# What CI would reject after a push: Qodana, dependency verification, workflow linters (docs/tooling.md §Préflight).
preflight: ; scripts/preflight
# Stage of the current branch: which checks a coding agent may run (CLAUDE.md §Verification pace).
stage-pr stage-prototype:
	@branch="$$(git branch --show-current)"; [ -n "$$branch" ] || { echo "$@: no branch is checked out"; exit 1; }; \
	  git config "branch.$$branch.fortlisaStage" $(@:stage-%=%) && echo "$$branch: $(@:stage-%=%) stage"
# Tests of the host scripts, on the host: they need git, which the dev image does not have.
test-scripts: ; bash scripts/tests/pace-test.sh && bash scripts/tests/prune-worktrees-test.sh
# Opt-in pre-push hook running `make preflight`, for every worktree of this clone.
hooks:
	@if [ -e "$(HOOK)" ] && ! cmp -s scripts/hooks/pre-push "$(HOOK)"; then \
	  echo "$(HOOK) exists and differs: remove it first"; exit 1; fi
	cp scripts/hooks/pre-push "$(HOOK)"
	@echo "pre-push hook installed: git push runs make preflight (skip once: git push --no-verify)"
