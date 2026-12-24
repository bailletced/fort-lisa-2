# Host shortcuts (ADR 0018): everything runs in the dev container.
DC := scripts/dc
export HOST_UID := $(shell id -u)
export HOST_GID := $(shell id -g)

.PHONY: check qa test shell server viz down image
check: ; $(DC) ./gradlew check
qa:    ; $(DC) ./gradlew qa
test:  ; $(DC) ./gradlew test
shell: ; $(DC) bash
server: ; GRADLE_ARGS="$(ARGS)" docker compose --profile server up server
viz:   ; docker compose --profile viz up viz
down:  ; docker compose --profile server --profile viz down
image: ; docker compose build dev
