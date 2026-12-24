# syntax=docker/dockerfile:1.12
# Dev image: the whole toolchain of fort-lisa (ADR 0018). Every pinned version and checksum
# below changes only through a `build: …` PR.

FROM alpine:3.23@sha256:469c9ea410b9215eaee7976ba6c0639039b444be8e5d638f7abbada189971eb2 AS tools
ARG TARGETARCH
ARG HADOLINT_VERSION=2.17.0
ARG ACTIONLINT_VERSION=1.7.12
ARG GITLEAKS_VERSION=8.30.1
ARG SHELLCHECK_VERSION=0.12.0
SHELL ["/bin/ash", "-eo", "pipefail", "-c"]
WORKDIR /tmp/tools
# busybox wget, tar and sha256sum are enough: no package manager needed.
RUN case "$TARGETARCH" in \
      arm64) hl=arm64;  hl_sum=10253e832d05a2a0abeae267260d2b046517b7e6249340f55672b6eb300f6ecf; \
             al=arm64;  al_sum=325e971b6ba9bfa504672e29be93c24981eeb1c07576d730e9f7c8805afff0c6; \
             gl=arm64;  gl_sum=e4a487ee7ccd7d3a7f7ec08657610aa3606637dab924210b3aee62570fb4b080; \
             sc=aarch64; sc_sum=67c620344c90f87fe229844d537bc45499c9e6bb93efeb136d0ccf05b6f51aed ;; \
      amd64) hl=x86_64; hl_sum=f6b18723466c74b16396a3d9a7018a7822592978a7246ddb6f4e2de1357706b3; \
             al=amd64;  al_sum=8aca8db96f1b94770f1b0d72b6dddcb1ebb8123cb3712530b08cc387b349a3d8; \
             gl=x64;    gl_sum=551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb; \
             sc=x86_64; sc_sum=11b3672390576d2dc9d7172d52d51a90f917100b07e0f840a1a96bcc6bc9294e ;; \
      *) echo "unsupported arch $TARGETARCH"; exit 1 ;; \
    esac; \
    gh=https://github.com; \
    wget -qO hadolint "$gh/hadolint/hadolint/releases/download/v${HADOLINT_VERSION}/hadolint-linux-${hl}"; \
    wget -qO actionlint.tgz "$gh/rhysd/actionlint/releases/download/v${ACTIONLINT_VERSION}/actionlint_${ACTIONLINT_VERSION}_linux_${al}.tar.gz"; \
    wget -qO gitleaks.tgz "$gh/gitleaks/gitleaks/releases/download/v${GITLEAKS_VERSION}/gitleaks_${GITLEAKS_VERSION}_linux_${gl}.tar.gz"; \
    wget -qO shellcheck.tgz "$gh/koalaman/shellcheck/releases/download/v${SHELLCHECK_VERSION}/shellcheck-v${SHELLCHECK_VERSION}.linux.${sc}.tar.gz"; \
    printf '%s  %s\n' "$hl_sum" hadolint "$al_sum" actionlint.tgz "$gl_sum" gitleaks.tgz "$sc_sum" shellcheck.tgz | sha256sum -c -; \
    mkdir -p /out; \
    install -m 0755 hadolint /out/hadolint; \
    tar -xzf actionlint.tgz -C /out actionlint; \
    tar -xzf gitleaks.tgz -C /out gitleaks; \
    tar -xzf shellcheck.tgz; install -m 0755 "shellcheck-v${SHELLCHECK_VERSION}/shellcheck" /out/shellcheck

FROM node:22-bookworm-slim@sha256:c88745c2d38bc82ba20d2bdfdb18423b1d2b8968dbcfc6dbae140044ed14b31e AS node

FROM eclipse-temurin:25-jdk-noble@sha256:4b8048a40721206a8880e8cd3a6a699fb3d94be4afb5c8ff587bbd8b303149a1
COPY --from=node /usr/local/bin/node /usr/local/bin/node
COPY --from=node /usr/local/lib/node_modules /usr/local/lib/node_modules
# Named volumes start as copies of these dirs, so 1777 lets the host UID write in them.
RUN ln -s ../lib/node_modules/npm/bin/npm-cli.js /usr/local/bin/npm \
 && ln -s ../lib/node_modules/npm/bin/npx-cli.js /usr/local/bin/npx \
 && mkdir -p /cache/gradle /cache/build-cache /cache/npm /home/dev /workspace/visualizer/node_modules \
 && chmod 1777 /cache/gradle /cache/build-cache /cache/npm /home/dev /workspace/visualizer/node_modules
COPY --from=tools /out/ /usr/local/bin/
# The container runs with the host UID (compose.yaml), which has no passwd entry: give it a writable HOME.
ENV FORTLISA_CONTAINER=1 \
    HOME=/home/dev \
    GRADLE_USER_HOME=/cache/gradle \
    npm_config_cache=/cache/npm \
    npm_config_update_notifier=false
WORKDIR /workspace
CMD ["sleep", "infinity"]
