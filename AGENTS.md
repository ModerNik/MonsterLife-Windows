# Monster Life preservation fork

Only push branches or tags to `ModerNik/MonsterLife-Windows` on GitHub. Only open
pull requests with that same repository as both head and base. Never publish
to the parent repository.

## Branches, commits and pull requests

- Keep `main` and `dev` permanent. Start every change from the latest `dev`
  on a topic branch named `<type>/<short-kebab-case-description>`, for example
  `feat/signed-apk-support`. Name temporary worktree directories after the
  branch with slashes replaced by hyphens.
- Use `type: message` or `type(scope): message` for commits and PR titles.
  Use a concise imperative description and a useful scope when needed.
  Never use `repo` as a scope. Release commits use `release <version>`.
- Never push directly to `dev` or `main`. Squash-merge each change through
  a PR into `dev`, even for one commit. Include a summary and verification
  results. Reserve `main` for release PRs from `dev` using a merge commit.
- After merging, refresh remote refs, verify the merged PR head and inspect
  tracked, untracked and ignored work. Preserve unfinished work and the
  primary checkout. Remove the merged topic's temporary worktree and local
  and remote topic branches once safe.

Before publishing, check `git remote get-url --push --all origin` and
`gh repo set-default --view`. Check the actual base repository in the PR tool
as well. If the destination is ambiguous or differs, stop before publishing.
For GitHub CLI PRs, specify `--repo ModerNik/MonsterLife-Windows` explicitly.
Do not bypass the local push hook. A new clone needs its own local Git and
GitHub CLI configuration.

Keep game packages, extracted libraries, saves and session traces private.
See [the signed APK plan](docs/SIGNED_APK_PLAN.md) for the preservation scope.
