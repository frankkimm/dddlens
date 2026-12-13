# Fixtures of deliveries

Neutral repositories for the acceptance tests of deliveries, built into git repositories with `GitFixture`: every
folder below `repositories/<name>/` is a branch, `tags.txt` names tags as `<tag> <branch>`.

- `shop-deploy`: definitions of deliveries – an application of applications (`apps/root.yaml`) that names the folder
  `apps/children` with an application set for `order` in `test` and `prod` (chart and values from two sources), an
  application for `shipping`, one of a product outside the workspace and one pointing at a missing branch; files of
  values per environment, one of them used by no definition.
- `charts`: the charts `order` and `shipping`; branch `main` and tag `v1.0` on branch `release-1`. The chart `order`
  brings rules of a mesh in `prod`.
- `catalog`: a catalogue with components, an interface, a product system and a business area.

The applications are those of the examples `example-order-adapters` (`order`) and `example-events-config`
(`shipping`).
