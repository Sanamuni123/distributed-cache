# Distributed Cache — LRU/LFU + Consistent Hashing

A hand-rolled distributed cache: the eviction algorithms (LRU, LFU) are built
from scratch — no `LinkedHashMap` shortcuts — and sharded across multiple
storage nodes using consistent hashing with virtual nodes, replication, and
failover reads. This is "build your own Memcached/Redis," one of the most
commonly asked system design interview questions (Google, Amazon, Microsoft
all ask variants of it), paired with "implement an LRU cache" (LeetCode 146),
one of the most commonly asked coding interview questions.

Built with Java 21, Spring Boot 3, multi-module Maven.

## Why this project exists

The [distributed-url-shortener](https://github.com/Sanamuni123/distributed-url-shortener)
project *uses* Redis for caching. This project proves I understand *how a
system like Redis works internally* — the eviction data structures, the
sharding strategy, and the replication/failover behavior — by building a
(deliberately smaller, but real) version of one.

## Architecture

```
                        ┌──────────────┐
                        │    Client    │
                        └──────┬───────┘
                               │  GET/PUT/DELETE /api/v1/cache/{key}
                        ┌──────▼────────┐
                        │  Coordinator   │  owns the consistent hash ring,
                        │  (gateway)     │  routes + replicates + fails over
                        └──┬─────┬─────┬─┘
              preference   │     │     │
              list (ring)  ▼     ▼     ▼
                     ┌────────┐┌────────┐┌────────┐
                     │ node-1 ││ node-2 ││ node-3 │   each holds one
                     │  LRU   ││  LRU   ││  LFU   │   in-memory shard
                     └────────┘└────────┘└────────┘
```

- **cache-common** — pure Java, zero framework dependencies: `LruCache`,
  `LfuCache`, and `ConsistentHashRing`. This is deliberate — the DSA logic is
  the point of the project, so it's isolated and trivially unit-testable
  without spinning up Spring or any infrastructure.
- **cache-node** — a Spring Boot service that holds one shard of the cache in
  memory (LRU or LFU, configurable) behind a small internal REST API. Not
  meant to be called by end clients directly.
- **cache-coordinator** — the public-facing gateway. Owns the
  `ConsistentHashRing`, resolves each key to its owning node(s), fans out
  writes for replication, and fails over reads to the next replica if a
  node doesn't respond.

## Design decisions & trade-offs

### 1. LRU cache — HashMap + hand-rolled doubly linked list

[`LruCache`](cache-common/src/main/java/com/sanamuni/cache/core/LruCache.java)
intentionally does **not** use `LinkedHashMap`'s built-in access-order mode,
even though that would be less code. The point of building this project is to
demonstrate the actual technique interviewers are checking for: a HashMap for
O(1) lookup plus a doubly linked list (with sentinel head/tail nodes to avoid
null-checks at the boundaries) for O(1) reordering and O(1) eviction from the
tail.

### 2. LFU cache — frequency buckets with a minFrequency pointer

[`LfuCache`](cache-common/src/main/java/com/sanamuni/cache/core/LfuCache.java)
implements the classic LeetCode-460 technique: a `key -> (value, frequency)`
map, plus a `frequency -> LinkedHashSet<key>` map of buckets. The
`LinkedHashSet` preserves insertion order within a bucket, so ties (multiple
keys at the same frequency) are broken by least-recently-used — matching real
cache semantics. A tracked `minFrequency` pointer makes eviction O(1) instead
of scanning for the minimum frequency on every eviction.

### 3. Consistent hashing with virtual nodes for sharding

[`ConsistentHashRing`](cache-common/src/main/java/com/sanamuni/cache/hashing/ConsistentHashRing.java)
maps each physical node to ~150 points on a hash ring (MD5-based) instead of
one point per node. Why this matters, concretely:

| Approach | What happens when a node is added/removed |
|---|---|
| `hash(key) % N` | Nearly every key remaps — cache is effectively wiped on any scale event. |
| Consistent hashing, 1 point/node | Only the arc adjacent to the changed node remaps, but load is uneven (arcs are unpredictable sizes). |
| Consistent hashing, ~150 virtual points/node (this project) | Only ~1/N of keys remap on average, **and** load stays evenly distributed, because each node's share of the ring is spread across many small arcs instead of one big one. |

This is verified directly in
[`ConsistentHashRingTest`](cache-common/src/test/java/com/sanamuni/cache/hashing/ConsistentHashRingTest.java) —
one test asserts that adding a 4th node to a 3-node ring remaps well under
half the keyspace (not "nearly everything," which is what naive modulo
hashing would do), and another asserts that removing a node only moves keys
that were on that node, leaving everyone else untouched.

### 4. Replication and failover — availability over strict consistency

For each key, the coordinator computes a **preference list**: the primary
owner plus `N-1` replicas, walking clockwise around the ring
(`ConsistentHashRing.getPreferenceList`).

- **Writes** fan out to every node in the preference list. A write is
  considered successful if **at least one** replica acknowledges it — this is
  an availability-favoring choice, not a strict quorum (`W > N/2`). A
  production system (e.g. Dynamo-style) would likely require a quorum write
  to guarantee read-your-writes consistency across replicas; this project
  documents that gap rather than implementing full quorum logic, since the
  goal here is demonstrating the sharding/replication *mechanism*, not
  building a CAP-theorem-correct store.
- **Reads** try the primary first; on failure (timeout, connection refused —
  not "key not found," which is a normal response) they fail over to the
  next replica. This is what lets the cluster keep serving a key even if its
  primary node is down, as long as one replica survives. Verified in
  [`ReplicationServiceTest`](cache-coordinator/src/test/java/com/sanamuni/cache/coordinator/ReplicationServiceTest.java)
  by mocking a primary-node failure and asserting the read still succeeds
  from the secondary.
- Verified live too, not just in tests — see "Manual failover demo" below.

### 5. Coarse-grained locking on each node

Each cache-node guards its `LruCache`/`LfuCache` with a single
`ReentrantLock` rather than finer-grained/striped locking (what a production
cache like Caffeine uses). This is a deliberate scope trade-off: correctness
under concurrency is straightforward to reason about and verify with a single
lock, and the real scalability lever in this design is horizontal (adding
more nodes via the ring), not squeezing more throughput out of one node's
internal lock.

### 6. Node join/leave via admin API

`POST /admin/nodes` and `DELETE /admin/nodes/{id}` let you add/remove nodes
from the ring at runtime without restarting the coordinator — this is what
lets you actually observe the "only ~1/N of keys move" property live instead
of just trusting the unit test (see the demo below).

## Running locally

### Docker Compose (3 nodes + coordinator)
```bash
docker compose up --build
```
Coordinator (public API) at `http://localhost:8080`. Nodes are internal
(`http://localhost:9001-9003`) but exposed on the host too for debugging.

### IntelliJ / local Maven
```bash
mvn clean install -DskipTests
# terminal 1
NODE_ID=node-1 PORT=9001 CACHE_CAPACITY=1000 CACHE_EVICTION_POLICY=LRU \
  java -jar cache-node/target/cache-node-0.1.0.jar
# terminal 2
NODE_ID=node-2 PORT=9002 CACHE_CAPACITY=1000 CACHE_EVICTION_POLICY=LRU \
  java -jar cache-node/target/cache-node-0.1.0.jar
# terminal 3
NODE_ID=node-3 PORT=9003 CACHE_CAPACITY=1000 CACHE_EVICTION_POLICY=LFU \
  java -jar cache-node/target/cache-node-0.1.0.jar
# terminal 4
CACHE_NODES="node-1=localhost:9001,node-2=localhost:9002,node-3=localhost:9003" \
  REPLICATION_FACTOR=2 java -jar cache-coordinator/target/cache-coordinator-0.1.0.jar
```

## API

**Write a key** (replicated to `REPLICATION_FACTOR` nodes)
```bash
curl -X PUT http://localhost:8080/api/v1/cache/user:42 \
  -H "Content-Type: application/json" -d '{"value": "hello-world"}'
# {"key":"user:42","replicatedTo":2,"replicationFactor":2}
```

**Read a key**
```bash
curl http://localhost:8080/api/v1/cache/user:42
# {"key":"user:42","value":"hello-world","servedBy":"node-2"}
```

**Ring state**
```bash
curl http://localhost:8080/admin/ring
```

## Manual failover demo

This is the part worth actually running before an interview, not just
reading about:

```bash
# 1. Write a key, note which node served the read
curl -X PUT localhost:8080/api/v1/cache/demo -d '{"value":"x"}' -H "Content-Type: application/json"
curl localhost:8080/api/v1/cache/demo   # note "servedBy"

# 2. Kill that node's process (or `docker compose stop cache-node-2`, etc.)

# 3. Read the same key again — it should still return 200, now served by a
#    different node in the preference list, proving replication + failover
curl localhost:8080/api/v1/cache/demo

# 4. Formally remove the dead node from the ring and confirm ring state updates
curl -X DELETE localhost:8080/admin/nodes/node-2
curl localhost:8080/admin/ring
```

This exact sequence was run manually against a local build during
development — see the trade-offs above for what's guaranteed (availability
for reads/writes as long as one replica survives) and what isn't (strict
read-your-writes consistency).

## Testing

```bash
mvn clean test   # 35 tests across all 3 modules, no external infra required
```
- `cache-common`: pure unit tests for LRU eviction order, LFU frequency/tie-
  breaking, and consistent-hash distribution/rebalancing properties
- `cache-node`: `@WebMvcTest` controller tests
- `cache-coordinator`: `RingManager` unit tests + `ReplicationService` tests
  that mock node failures with Mockito to verify failover behavior

## Load testing

```bash
k6 run --env BASE_URL=http://localhost:8080 load-test/k6-script.js
```
Ramps 0→80 virtual users mixing 20% writes / 80% reads across a rotating key
set, asserting p95 latency stays under 500ms.

## Roadmap / possible extensions
- [ ] Quorum reads/writes (configurable `R`/`W`) instead of "any replica"
- [ ] Gossip-based failure detection instead of manual admin removal
- [ ] Persist ring membership so a coordinator restart doesn't need re-seeding
- [ ] Segmented/striped locking per node for higher single-node throughput
