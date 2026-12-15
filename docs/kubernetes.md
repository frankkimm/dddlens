# Running dddlens in Kubernetes

The web UI of dddlens ([ui.md](ui.md)) runs as well in a cluster: one pod, a volume for the copies of the
repositories and the outputs, the workspace file from a ConfigMap. This page shows how to build the image, how to
install the chart `charts/dddlens` and what to keep in mind for security.

The chart is described by dddlens itself: the self description (`src/dddlens/dddlens-workspace.yaml`) names it
under `deployments`, so that its tree of resources appears in the operations view ([operations.md](operations.md)).

## Building the image

```text
mvn -Pui,container -pl dddlens-image -am package
```

The profile `container` of the module `dddlens-image` builds `dddlens-ui:<version>` from
`dddlens-ui/src/main/docker/Dockerfile` with the local Docker. It is not part of the normal build. The image

- runs as user `10001` without root,
- brings Graphviz for PlantUML images with `layout: graphviz-local` (the default layout, Graphviz as WebAssembly,
  needs no installation), git for fetching the repositories of the workspace and the
  certificates of the certificate authorities for HTTPS,
- checks during the build that the base image has Java 25 and that `dot` and `git` are there, with a clear message
  if not,
- carries no secret and no file of the workspace: those come from the cluster.
- starts the web UI (`java -jar /opt/dddlens/dddlens.jar ui …`) and has the command line on its `PATH`:
  `kubectl exec deploy/<deployment> -- dddlens run /workspace/dddlens-workspace.yaml` or
  `docker run --rm --network none --entrypoint dddlens dddlens-ui:<version> --version`.

| Property | Default | Meaning |
|---|---|---|
| `dddlens.container.baseImage` | `eclipse-temurin:25-jre` | base image with Java 25 |
| `dddlens.container.packages` | `apt-get` | the package manager that installs Graphviz, git and the certificates: `apt-get` (Debian, Ubuntu), `apk` (Alpine), `microdnf` (Red Hat UBI minimal), or `none` when the base image brings all three |
| `dddlens.container.image` | `dddlens-ui:<version>` | name and tag of the image |

### Base image of your own

Organisations often allow only base images from their own registry. Any image with Java 25 and a shell works, either
with one of the package managers `apt-get`, `apk` or `microdnf` or with Graphviz, git and the certificates already
installed:

```text
mvn -Pui,container -pl dddlens-image -am package \
  -Ddddlens.container.baseImage=registry.example.com/base/java:25 \
  -Ddddlens.container.packages=none \
  -Ddddlens.container.image=registry.example.com/tools/dddlens-ui:0.3.0
docker push registry.example.com/tools/dddlens-ui:0.3.0
```

The default base image Eclipse Temurin carries the GNU General Public License, Version 2 with the Classpath
Exception, Graphviz the Eclipse Public License, Version 2.0, git the GNU General Public License, Version 2 (a program of
its own that dddlens calls), the certificates the Mozilla Public License, Version 2.0 (noted in `allowed-licenses.txt`).
Tried with `eclipse-temurin:25-jre` (`apt-get`), `eclipse-temurin:25-jre-alpine` (`apk`) and
`registry.access.redhat.com/ubi10/openjdk-25-runtime` (`microdnf`).

## Docker Desktop

With Kubernetes switched on in Docker Desktop, the image built locally is used without a registry. Besides Docker
the steps need the command line tools `kubectl` (Docker Desktop brings it) and `helm` (Helm 3 or 4, installed on
its own, see https://helm.sh/docs/intro/install/). dddlens renders charts with a Helm library of its own, but
installing its chart in a cluster takes the `helm` command; check both first, so that a missing tool shows before
the image is built:

```text
helm version && kubectl version --client
mvn -Pui,container -pl dddlens-image -am package
helm install dddlens charts/dddlens -f charts/dddlens/values-docker-desktop.yaml \
  --namespace dddlens --create-namespace --set-file workspace=path/to/dddlens-workspace.yaml
kubectl --namespace dddlens port-forward service/dddlens 8686:8686
```

Then the web UI is at `http://127.0.0.1:8686`. `values-docker-desktop.yaml` sets the tag of the local build,
`pullPolicy: Never` and a smaller volume.

### Docker Desktop in the mode kind, and kind

Docker Desktop runs Kubernetes either with kubeadm or with kind (Settings → Kubernetes → cluster provisioning
method). Only kubeadm sees the images of the local Docker. With kind the nodes are containers with an image store of
their own, and the pod ends in `ErrImageNeverPull`. Load the image into the nodes once after each build, then
install as above:

```text
mvn -Pui,container -pl dddlens-image -am package
sh dddlens-ui/src/main/docker/load-into-cluster.sh
helm upgrade --install dddlens charts/dddlens -f charts/dddlens/values-docker-desktop.yaml \
  --namespace dddlens --create-namespace --set-file workspace=path/to/dddlens-workspace.yaml
kubectl --namespace dddlens rollout restart deployment/dddlens   # only when the tag stayed the same
```

The script takes the newest image `dddlens-ui` of the local Docker (or the one named as first argument) and imports
it into every node of Docker Desktop with `docker save … | docker exec -i <node> ctr --namespace k8s.io images
import -`. For a cluster of kind itself name the cluster as second argument; the script then calls `kind load
docker-image`. On Windows it runs in Git Bash or WSL. With kubeadm there is nothing to load, and the script says so.

Docker Desktop hides the containers of its nodes unless *Show system containers (advanced)* is on (Settings →
Kubernetes). `docker ps` then lists no node, although `kubectl get nodes` names `desktop-control-plane`. The script
notices this and stops with that hint instead of loading nothing; turn the setting on and run it again. Where that
is not wanted, push the image to a registry the cluster pulls from and set `image.repository`, `image.tag` and
`image.pullPolicy` in the values instead.

## Values

| Value | Default | Meaning |
|---|---|---|
| `image.repository`, `image.tag` | `dddlens-ui`, the version of dddlens (`0.4.0` in release 0.4.0) | the image; always a fixed state, never `latest` |
| `workspace` | an empty workspace | the workspace file, mounted as `/workspace/dddlens-workspace.yaml`; `--set-file workspace=…` takes a file |
| `persistence.enabled`, `size`, `storageClassName` | on, `5Gi`, default class | volume for the copies of the repositories and the outputs below `/workspace` |
| `home.path` | `/var/lib/dddlens` | the path of the central folder of dddlens (`DDDLENS_HOME`) in the container; the chart mounts the sub folder `dddlens-home` of the same volume there (`subPath`), so it survives a restart of the pod: caches, unpacked native libraries, the local Maven repository (`m2`) and the temporary files (`tmp`), see [ui.md](ui.md#central-folder-dddlens_home) |
| `service.type`, `service.port` | `ClusterIP`, `8686` | the service |
| `ingress.enabled` | off | an ingress for `ingress.host`; see security |
| `credentials.existingSecret` | – | a Secret with the keys `git-credentials` and `settings.xml` |
| `credentials.gitCredentials`, `mavenSettings` | – | the same as values, written into a Secret of the chart |
| `maven.settingsSecret`, `git.credentialsSecret`, `git.sshSecret`, `helm.repositoriesSecret`, `certificates.secret` | – | access in an isolated network, see below |
| `configurations` | – | configurations of the applications by name, mounted as `/etc/dddlens/configurations/<name>.yaml` |
| `extraEnv`, `extraVolumes`, `extraVolumeMounts` | – | further environment variables, volumes and mounts of the container, e.g. a proxy |
| `resources` | 500m / 1Gi requested, 2 / 3Gi limit | the analysis of large workspaces needs memory |
| `podSecurityContext`, `securityContext` | no root, no privilege escalation, read-only root file system, no capabilities | |

The probes ask `/api/query/status`. The workspace in the pod names its repositories by URL, as on a computer without
the sources checked out ([workspace.md](workspace.md)); the copies land on the volume and are used again after a
restart.

## Running in an isolated network

Inside an organisation the pod usually reaches neither GitHub nor Maven Central nor public chart repositories, and the
hosts it does reach carry certificates of the organisation's own certificate authority. Everything it needs for that
comes from Secrets made outside the chart; logins never stand as values in the release history.

### What the image brings

dddlens loads some of its parts only when a workspace needs them. The image carries all of them in a Maven repository
of its own (`/opt/dddlens/repository`), which joins the local Maven repository of the pod at its start:

| Loaded on demand | When |
|---|---|
| `dddlens-deployment` with the native library of Helm (`com.marcnuri.helm-java:linux-amd64`, `linux-arm64`) | the workspace names `deployments` |
| `dddlens-renderer-plantuml`, `dddlens-renderer-nomnoml` | images of the diagrams (on by default) |
| `dddlens-renderer-bpmn` | images of the processes |
| `dddlens-ui`, `dddlens-cli` | the web UI and the command line themselves: the start artifact `/opt/dddlens/dddlens.jar` resolves them from here |

While the image is built, the start artifact resolves the web UI and the command line offline from this repository
(`--prepare`), and `RepositoryCheck` resolves each of them with its dependencies offline and from this
repository only; if one is missing, the build stops with its name. Every Maven build of the module `dddlens-image`
fills this repository in `target/repository`, with the parent POM of dddlens and the imported BOMs, and runs the
same check, also without the profile `container`, so that a gap shows before Docker.
Building the image needs network access once, for the native libraries of Linux. What still needs a repository at run
time are the artifacts of the analysed applications: they come through the mirror below.

### Configurations of the applications

The `dddlens.yaml` of an application comes either from its repository, like the sources, or from the chart:

```yaml
workspace: |
  version: 1
  applications:
    - name: order
      repository: { url: "https://git.example.com/shop/order.git", tag: v2.4.0 }
      config: repo:src/dddlens/dddlens.yaml          # in the copy of the repository
    - name: billing
      repository: { url: "https://git.example.com/shop/billing.git", tag: v1.9.0 }
      config: /etc/dddlens/configurations/billing.yaml   # from the chart
configurations:
  billing: |
    version: 1
    basePackage: com.example.billing
```

The prefix `repo:` ([workspace.md](workspace.md)) causes no download of its own: it reads the copy of the repository
that dddlens fetches for `repository` anyway, with the Git access below; without network access the state already
in the copy counts.

### Maven: an internal mirror

The artifacts of the analysed applications and the modules dddlens loads on demand come through a mirror such as
Artifactory. Its `settings.xml` lies in a Secret:

```text
kubectl --namespace dddlens create secret generic dddlens-maven --from-file=settings.xml
```

```xml
<settings>
  <mirrors>
    <mirror><id>internal</id><mirrorOf>*</mirrorOf><url>https://repo.example.com/maven/</url></mirror>
  </mirrors>
  <servers>
    <server><id>internal</id><username>dddlens</username><password>…</password></server>
  </servers>
</settings>
```

```yaml
maven:
  settingsSecret: dddlens-maven
```

### Git: token or SSH key

Over HTTPS git takes lines as `git credential-store` writes them (`https://user:token@git.example.com`); over SSH a
key and the known hosts, so that no unknown host is accepted:

```text
kubectl --namespace dddlens create secret generic dddlens-git --from-file=git-credentials
kubectl --namespace dddlens create secret generic dddlens-ssh --from-file=ssh-privatekey=id_ed25519 \
  --from-file=known_hosts
```

```yaml
git:
  credentialsSecret: dddlens-git
  sshSecret: dddlens-ssh
```

### Helm: internal chart repositories

Missing dependency charts are fetched from the repositories the charts name ([operations.md](operations.md)). The
Secret holds a `repositories.yaml` as `helm repo add` writes it, with the internal repositories and their logins,
and optionally `registry-config.json` for OCI registries. Without access to any chart repository set
`deployments.buildDependencies: false` in the workspace file instead.

```text
kubectl --namespace dddlens create secret generic dddlens-helm --from-file=repositories.yaml
```

```yaml
helm:
  repositoriesSecret: dddlens-helm
```

### Certificate authorities of one's own

One PEM certificate per key. Before the web UI starts, a container of the pod adds them to the certificate
authorities of the image: as a truststore for Java (the web UI, Maven) and as a bundle for git and Helm.

```text
kubectl --namespace dddlens create secret generic dddlens-ca --from-file=root-ca.crt --from-file=issuing-ca.crt
```

```yaml
certificates:
  secret: dddlens-ca
```

### Proxy and further settings

```yaml
extraEnv:
  - name: HTTPS_PROXY
    value: http://proxy.example.com:3128
  - name: NO_PROXY
    value: .example.com
```

`extraVolumes` and `extraVolumeMounts` add volumes, e.g. a ConfigMap with further files.

### Central folder (DDDLENS_HOME)

The image sets `DDDLENS_HOME=/var/lib/dddlens`; the chart puts it on the volume with `home.path`. The image creates
its sub folders `m2` and `tmp` before Java starts, so that an empty volume works from the first start. What the folder
holds (settings, logs, caches of the renderers and of Helm) is described in
[ui.md, Central folder (DDDLENS_HOME)](ui.md#central-folder-dddlens_home).

## Security

- **No login.** The web UI has no login of its own and can change the workspace (fixes, rules, runs). Keep the
  ingress off and use `kubectl port-forward`, or put an ingress with authentication in front of it (e.g. an
  OAuth2 proxy) and set `ingress.enabled: true` only then.
- **Secrets.** Access to private Git and Maven repositories comes from a Secret, best one made outside the chart
  (`credentials.existingSecret`). Git reads it through the credential store, Maven as `~/.m2/settings.xml`. Values
  with credentials end up in the release history of Helm; prefer the existing Secret.
- **Dependency charts.** By default a run fetches missing dependency charts from the repositories the charts name
  (see [Operations view](operations.md)). In a cluster without access to them, or to keep the pod offline, set
  `deployments.buildDependencies: false` in the workspace file; logins for private chart repositories belong into
  the Helm configuration in the volume of the pod, not into the values of the chart.
- **Service account.** The pod mounts no token of the service account: dddlens never talks to the cluster. It reads
  repositories and renders charts on its own.
- **One pod.** The volume is written by one web UI only; the deployment replaces the pod instead of rolling.
