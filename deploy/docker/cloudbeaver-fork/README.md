# CloudBeaver fork build (`cloudbeaver-fork`)

Self-contained Docker build for **our fork** of CloudBeaver, including the forked
DBeaver core (where the Kerberos plugins live). One command, only Docker required.

```bash
./build.sh                      # -> solomatovs/cloudbeaver:<product-version>  (+ :latest)
VERSION=26.1.3-krb ./build.sh   # override the derived version
REGISTRY=me IMAGE_NAME=cb ./build.sh
IMAGE=my/cb:dev ./build.sh      # override the full tag outright
./build.sh --no-cache           # extra args go straight to `docker build`
```

The version tag is read automatically from `server/product/web-server/CloudbeaverServer.product`
(e.g. `26.1.3.qualifier` → `26.1.3`), so the tag always matches the CloudBeaver
version actually built. After building:

```bash
docker push solomatovs/cloudbeaver:<version>
docker push solomatovs/cloudbeaver:latest
```

## Why this exists

Upstream splits the build in two:

| Upstream piece | What it does |
|---|---|
| `deploy/build-backend.sh`, `deploy/build-frontend.sh` | **compile** the product (need JDK 21 + Maven/Tycho + Node + Yarn on the host) |
| `deploy/docker/cloudbeaver-ce/Dockerfile` | only **packages** an already-built product (`COPY cloudbeaver …`) |

There is no upstream Dockerfile that builds from source. This directory adds one:
a multi-stage `Dockerfile` that puts the toolchain in a container and runs
upstream's own build scripts, so the whole thing builds with `docker build`.

## Design rules (so upstream merges stay painless)

1. **Everything is additive.** All files live under this new directory
   (`deploy/docker/cloudbeaver-fork/`). No upstream file is modified, so
   `git merge upstream/devel` never conflicts on our build tooling.
2. **We call upstream scripts, not copies.** The backend stage runs
   `deploy/build-backend.sh` verbatim. When upstream changes their build, the
   change shows up in *their* file's diff at merge time — visible, not hidden.
3. **The only deviation from upstream packaging** is the runtime base image: we
   use `eclipse-temurin:21-jdk` directly instead of `dbeaver/base-java:stable`,
   because upstream's `base-java/Dockerfile` has a broken `COPY java.security*`
   (no such file in the folder). Same user/fonts/locale/entrypoint otherwise.

## Build context and the sibling repos

The build needs three repos laid out side by side:

```
<root>/
  cloudbeaver/      <- this fork  (build context is this dir's PARENT)
  dbeaver/          <- fork: DBeaver core + our Kerberos plugins
  dbeaver-common/   <- upstream dependency, cloned automatically by build-backend.sh
```

`build.sh` sets the build context to `<root>` and `Dockerfile.dockerignore`
strips everything except `cloudbeaver/` and `dbeaver/`. The build uses the
**local working trees** of both forks — no push needed to test local changes.

## What the image contains

- CloudBeaver CE server product built from the fork (Tycho, `-Dheadless-platform`)
- Frontend bundle (`product-default`)
- Runtime: JDK 21, the `dbeaver` user (uid/gid 8978), entrypoint `launch-product.sh`

`yarn test` is intentionally skipped during the image build (run it in CI).

## Caching / rebuild speed

Maven (`~/.m2`) and Yarn (global) caches are BuildKit cache mounts, so the first
build downloads dependencies and later rebuilds (e.g. after editing Kerberos
code) are much faster. Force a clean build with `./build.sh --no-cache`.
