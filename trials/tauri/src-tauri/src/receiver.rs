use std::collections::{BTreeMap, BTreeSet};
use std::time::Duration;

#[derive(Debug, Clone, Eq, PartialEq)]
#[cfg_attr(feature = "host", derive(serde::Deserialize), serde(rename_all = "camelCase"))]
pub struct SessionRef {
    pub id: String,
    pub host: String,
    pub address: String,
    pub account: String,
    pub workspace: String,
    pub remote_id: String,
    pub host_epoch: u32,
    pub controller_epoch: u32,
}

#[derive(Debug, Clone, Copy, Eq, PartialEq)]
#[cfg_attr(feature = "host", derive(serde::Deserialize), serde(rename_all = "lowercase"))]
pub enum Mode {
    Terminal,
    Agent,
}

#[derive(Debug, Clone, Copy, Eq, PartialEq)]
#[cfg_attr(feature = "host", derive(serde::Deserialize, serde::Serialize), serde(rename_all = "lowercase"))]
pub enum Operation {
    Send,
    Request,
    Prepare,
    Setup,
    Cancel,
    Allow,
    Deny,
    Disconnect,
    Verify,
    Lock,
    Unlock,
}

#[derive(Debug, Clone)]
#[cfg_attr(feature = "host", derive(serde::Deserialize), serde(deny_unknown_fields))]
pub struct Action {
    pub target: SessionRef,
    pub revision: u32,
    pub op: Operation,
    pub id: Option<String>,
    pub text: Option<String>,
}

#[derive(Debug, Clone)]
#[cfg_attr(feature = "host", derive(serde::Serialize))]
pub struct Effect {
    pub session: String,
    pub kind: Operation,
    pub id: String,
    pub text: String,
}

#[derive(Debug, Default, Clone)]
#[cfg_attr(feature = "host", derive(serde::Serialize))]
pub struct Snapshot {
    pub revision: u32,
    pub locked: bool,
    pub offline: BTreeSet<String>,
    pub pending: BTreeMap<String, String>,
    pub remaining: BTreeMap<String, u64>,
    pub journal: Vec<Effect>,
}

// Host authority for the sealed synthetic fixture. No process, network or disk adapter.
pub struct Receiver {
    routes: Vec<(SessionRef, Mode)>,
    seen: BTreeSet<String>,
    deadlines: BTreeMap<String, Duration>,
    state: Snapshot,
}

impl Receiver {
    pub fn new(routes: Vec<(SessionRef, Mode)>) -> Self {
        Self {
            routes,
            seen: BTreeSet::new(),
            deadlines: BTreeMap::new(),
            state: Snapshot::default(),
        }
    }

    pub fn snapshot(&self, now: Duration) -> Snapshot {
        if self.state.locked {
            return Snapshot {
                locked: true,
                revision: self.state.revision,
                ..Snapshot::default()
            };
        }
        let mut snapshot = self.state.clone();
        for (session, deadline) in &self.deadlines {
            let millis = deadline.saturating_sub(now).as_millis() as u64;
            snapshot.remaining.insert(session.clone(), millis);
        }
        snapshot
    }

    pub fn apply(&mut self, action: Action, now: Duration) -> Result<(), &'static str> {
        use Operation::*;
        let Action { target, revision, op, id, text } = action;
        let state = &mut self.state;
        if revision != state.revision || state.locked != (op == Unlock) {
            return Err("stale");
        }
        let next = revision.checked_add(1).ok_or("full")?;
        let (session, mode) = self.routes.iter().find(|(item, _)| item == &target).ok_or("route")?;
        let host = &session.host;
        match op {
            Lock | Unlock => {
                state.locked = op == Lock;
                state.pending.clear();
                self.deadlines.clear();
            }
            Verify => {
                if !state.offline.remove(host) {
                    return Err("online");
                }
            }
            _ if state.offline.contains(host) => return Err("offline"),
            Disconnect => {
                state.offline.insert(host.clone());
                for (item, _) in &self.routes {
                    if item.host == *host {
                        state.pending.remove(&item.id);
                        self.deadlines.remove(&item.id);
                    }
                }
            }
            Send | Request | Prepare | Setup | Cancel | Allow | Deny => {
                let id = id.ok_or("id")?;
                if id.is_empty() || id.len() > 48 || !id.bytes().all(|b| {
                    b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'-'
                }) {
                    return Err("id");
                }
                if matches!(op, Send | Request | Prepare) && (self.seen.len() >= 512 || self.seen.contains(&id)) {
                    return Err("reused");
                }
                if op != Cancel && state.journal.len() >= 256 {
                    return Err("full");
                }
                if matches!(op, Request | Prepare) {
                    let required = if op == Request { Mode::Agent } else { Mode::Terminal };
                    if *mode != required || state.pending.contains_key(&session.id) {
                        return Err("request");
                    }
                    self.deadlines.insert(session.id.clone(), now + Duration::from_secs(60));
                    state.pending.insert(session.id.clone(), id.clone());
                } else {
                    let text = if op == Send {
                        let body = text.ok_or("text")?;
                        if *mode != Mode::Terminal || body.is_empty() || body.len() > 4096 {
                            return Err("text");
                        }
                        body
                    } else {
                        let required = if matches!(op, Setup | Cancel) { Mode::Terminal } else { Mode::Agent };
                        if *mode != required || state.pending.get(&session.id) != Some(&id)
                            || (op != Cancel && now >= *self.deadlines.get(&session.id).ok_or("expired")?)
                        {
                            return Err("stale");
                        }
                        state.pending.remove(&session.id);
                        self.deadlines.remove(&session.id);
                        String::new()
                    };
                    if op != Cancel {
                        state.journal.push(Effect { session: session.id.clone(), kind: op, id: id.clone(), text });
                    }
                }
                self.seen.insert(id);
            }
        }
        state.revision = next;
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn target(name: &str) -> SessionRef {
        SessionRef {
            id: name.to_owned(),
            host: name[..1].to_owned(),
            address: format!("{}.example.invalid", &name[..1]),
            account: "fixture".into(),
            workspace: "project".into(),
            remote_id: format!("run-{name}"),
            host_epoch: 1,
            controller_epoch: 1,
        }
    }

    fn receiver() -> Receiver {
        Receiver::new(vec![
            (target("A1"), Mode::Terminal),
            (target("A2"), Mode::Agent),
            (target("B1"), Mode::Terminal),
        ])
    }

    fn action(op: Operation, session: &str, revision: u32) -> Action {
        Action {
            op,
            target: target(session),
            revision,
            id: Some("event".into()),
            text: Some("marker".into()),
        }
    }

    #[test]
    fn rejects_wrong_controller_replay_overflow_and_agent_input() {
        let mut receiver = receiver();
        let mut send = action(Operation::Send, "B1", 0);
        send.target.controller_epoch += 1;
        assert!(receiver.apply(send, Duration::ZERO).is_err());
        let mut large = action(Operation::Send, "A1", 0);
        large.text = Some("x".repeat(4097));
        assert!(receiver.apply(large, Duration::ZERO).is_err());
        assert!(receiver.apply(action(Operation::Send, "A2", 0), Duration::ZERO).is_err());
        receiver.apply(action(Operation::Send, "B1", 0), Duration::ZERO).unwrap();
        assert!(receiver.apply(action(Operation::Send, "A1", 1), Duration::ZERO).is_err());
        let state = receiver.snapshot(Duration::ZERO);
        assert_eq!(state.journal.len(), 1);
        let item = &state.journal[0];
        assert_eq!(item.kind, Operation::Send);
        assert_eq!(item.session, "B1");
        assert_eq!(item.text, "marker");
        assert_eq!(item.id, "event");
    }

    #[test]
    fn one_decision_only_before_expiry() {
        for op in [Operation::Allow, Operation::Deny] {
            let mut receiver = receiver();
            receiver.apply(action(Operation::Request, "A2", 0), Duration::ZERO).unwrap();
            receiver.apply(action(op, "A2", 1), Duration::from_secs(59)).unwrap();
            assert!(receiver.apply(action(op, "A2", 2), Duration::from_secs(59)).is_err());
            assert_eq!(receiver.snapshot(Duration::from_secs(59)).journal.len(), 1);
        }
        let mut receiver = receiver();
        receiver.apply(action(Operation::Request, "A2", 0), Duration::ZERO).unwrap();
        assert!(receiver.apply(action(Operation::Allow, "A2", 1), Duration::from_secs(60)).is_err());
    }

    #[test]
    fn disconnect_and_lock_revoke_old_intent() {
        let mut receiver = receiver();
        for (revision, op) in [Operation::Request, Operation::Disconnect, Operation::Verify,
            Operation::Lock, Operation::Unlock].into_iter().enumerate() {
            receiver.apply(action(op, "A2", revision as u32), Duration::ZERO).unwrap();
            if op == Operation::Lock {
                assert!(receiver.apply(action(Operation::Send, "B1", 4), Duration::ZERO).is_err());
            }
        }
        assert!(receiver.apply(action(Operation::Allow, "A2", 5), Duration::ZERO).is_err());
        assert!(receiver.snapshot(Duration::ZERO).journal.is_empty());
    }

    #[test]
    fn setup_is_bound_to_one_preview_until_cancel_disconnect_or_expiry() {
        use Operation::*;
        let mut control = receiver();
        control.apply(action(Prepare, "B1", 0), Duration::ZERO).unwrap();
        assert!(control.apply(action(Setup, "A1", 1), Duration::ZERO).is_err());
        control.apply(action(Setup, "B1", 1), Duration::ZERO).unwrap();
        assert!(control.apply(action(Setup, "B1", 2), Duration::ZERO).is_err());
        assert_eq!(control.snapshot(Duration::ZERO).journal.len(), 1);
        for steps in [&[Cancel][..], &[Disconnect, Verify], &[]] {
            let mut receiver = receiver();
            receiver.apply(action(Prepare, "B1", 0), Duration::ZERO).unwrap();
            for (index, &op) in steps.iter().enumerate() {
                receiver.apply(action(op, "B1", index as u32 + 1), Duration::ZERO).unwrap();
            }
            let now = if steps.is_empty() { Duration::from_secs(60) } else { Duration::ZERO };
            let state = receiver.snapshot(now);
            assert!(receiver.apply(action(Setup, "B1", state.revision), now).is_err());
            assert!(receiver.snapshot(now).journal.is_empty());
        }
    }
}
