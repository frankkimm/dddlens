#!/usr/bin/env sh
# Loads the image of the web UI built locally into a local Kubernetes cluster that does not see the images of the
# local Docker: Docker Desktop in the mode kind (pods end in ErrImageNeverPull) or a cluster of kind itself.
# Docker Desktop in the mode kubeadm needs nothing; it sees the local images.
#
#   sh dddlens-ui/src/main/docker/load-into-cluster.sh [image] [cluster]
#
# image   name and tag, default the newest image dddlens-ui of the local Docker
# cluster name of a cluster of kind; without it the nodes of Docker Desktop (desktop-control-plane, desktop-worker…)
#
# Docker Desktop hides the containers of its nodes unless "Show system containers (advanced)" is on in the settings of
# Kubernetes; the script then names that setting instead of loading nothing.
set -eu

image=${1:-}
if [ -z "$image" ]; then
  image=$(docker images dddlens-ui --format "{{.Repository}}:{{.Tag}}" | head -n 1)
fi
if [ -z "$image" ]; then
  echo "No image dddlens-ui in the local Docker; build it first: mvn -Pui,container -pl dddlens-image -am package" >&2
  exit 1
fi
cluster=${2:-}

if ! docker image inspect "$image" > /dev/null 2>&1; then
  echo "The image $image is not in the local Docker; build it first: mvn -Pui,container -pl dddlens-image -am package" >&2
  exit 1
fi

if [ -n "$cluster" ]; then
  # a cluster of kind: kind brings the command for it
  kind load docker-image "$image" --name "$cluster"
  exit 0
fi

nodes=$(docker ps --format '{{.Names}}' | grep -E '^desktop-(control-plane|worker[0-9]*)$' || true)
if [ -z "$nodes" ]; then
  # the cluster tells its nodes even where Docker hides their containers
  cluster_nodes=$(kubectl get nodes -o name 2> /dev/null | sed 's|^node/||' || true)
  if printf '%s\n' "$cluster_nodes" | grep -qE '^desktop-(control-plane|worker[0-9]*)$'; then
    echo "Docker Desktop runs Kubernetes in the mode kind, but the containers of its nodes are hidden, so the image" >&2
    echo "cannot be loaded. Turn on Settings > Kubernetes > Show system containers (advanced) in Docker Desktop and" >&2
    echo "run this script again, or push the image to a registry the cluster pulls from (image.repository in the" >&2
    echo "values of the chart)." >&2
    exit 1
  fi
  if [ -z "$cluster_nodes" ]; then
    echo "No node of Docker Desktop in the mode kind found, and kubectl names no node; check that the cluster runs and" >&2
    echo "kubectl points to it. In the mode kubeadm the local image is seen without loading." >&2
    exit 1
  fi
  echo "No node of Docker Desktop in the mode kind found; in the mode kubeadm the local image is seen without loading." >&2
  exit 0
fi
for node in $nodes; do
  echo "Loading $image into $node"
  docker save "$image" | docker exec -i "$node" ctr --namespace k8s.io images import -
done
