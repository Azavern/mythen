# Mythen

Mythen is a planned Android app for controlling AI tools on servers you choose. Open multiple terminals, supervise an existing agent or chat with a model. Bring your own VPS and provider access, or run a compatible model on your machine. Mythen supplies no hosted service.

**Project stage** · The [foundation review](docs/_meta/audits/2026-12-23-consistency.md) led to a [15-phase implementation plan](docs/planning/ROADMAP.md). The first proposed task tests whether input and permissions stay with the right session after an interruption. There is no installable app yet.

[Read the documentation](docs/README.md) · [Review the Gate 2 plan](docs/_meta/PLAN.md) · [See approved discovery scope](docs/_meta/DISCOVERY.md) · [Current status](docs/_meta/STATUS.md)

## First use

A first-time user can follow a guided route from choosing a VPS to a verified model response. An experienced user can skip the tutorial. Practice and replay preserve existing sessions. Every live setup action requires its own approval.

| Mode | Planned experience |
| --- | --- |
| Terminal | Use a shell on the selected host with separate sessions for each task |
| Agent | Follow supported tools and handle verified approval requests |
| Chat | Ask a model a question without granting access to commands or files |

## Roadmap

1. [Compare Android candidates](docs/planning/phases/01-trial.md) with the same two hosts and three sessions. Build the [mobile terminal](docs/planning/phases/04-terminal.md), [agent controls](docs/planning/phases/05-agents.md) and [Chat](docs/planning/phases/07-chat.md).
2. [Guide a first model response](docs/planning/phases/08-providers.md), protect saved data, add optional notifications and [verify personal Android stability](docs/planning/phases/11-personal.md).
3. Add [owner-hosted workspaces](docs/planning/phases/12-membership.md) with independent member sessions and [explicit sharing](docs/planning/phases/13-sharing.md).
4. Expand to [Windows desktop](docs/planning/phases/14-windows.md) with local and remote execution and [on-device Android Chat](docs/planning/phases/15-device.md) on compatible phones. Each milestone has its own [release checks](docs/planning/RELEASE.md).

Mythen will be free with optional donations. VPS and AI charges depend on the user's choices. The owner has selected MPL 2.0 for project source code. See the [governance notes](docs/research/governance.md) for licensing scope and contribution plans.
