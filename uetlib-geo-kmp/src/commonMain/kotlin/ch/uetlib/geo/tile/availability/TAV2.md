# TAV2

TAV2 preserves exact tile availability, including absent tiles with present descendants.

## Wire format

The header is eight bytes:

| Bytes | Field                                                        |
|-------|--------------------------------------------------------------|
| 4     | ASCII `TAV2`                                                 |
| 4     | CRS identifier, nonzero signed 32-bit integer, little-endian |

The body is a depth-first bit stream, most-significant bit first, without field alignment; trailing bits in the final
byte are ignored.

| Code | Meaning                                                                                                                        |
|------|--------------------------------------------------------------------------------------------------------------------------------|
| `00` | Tile and all descendants absent.                                                                                               |
| `01` | Tile and all descendants through inclusive depth `M` present; `M` is the next 5 bits and must satisfy node level ≤ `M` ≤ `30`. |
| `10` | Tile present; four children follow.                                                                                            |
| `11` | Tile absent; four children follow.                                                                                             |

An internal node's four children follow in top-left, top-right, bottom-left, bottom-right order.
At least one child must be otehr than `00`.

This defines a quad-tree. Its depth must be at most 30.

## Conformance

```text
54 41 56 32 11 0F 00 00 D1 00
```

The CRS is 3857. The root is absent; its top-left child and all of that child's descendants
through zoom 2 are present. The other root children are absent. The derived zoom bounds are
1 and 2.

Present: `1/0/0`, `2/1/1`. Absent: `0/0/0`, `1/1/0`, `2/0/2`, `3/0/0`.

## Changes from TAV1

- Change the magic to `TAV2` so TAV1 readers reject the new format.
- Add `11` for absent internal nodes with descendants.
- Remove stored min/max zoom; both can be derived from the quad-tree.
- Removed flags, and reserved byte; They were not used.
[12_Build, test and publish tag to Artifactory.txt](../../../../../../../../../../../../Downloads/logs_133828470028/publish%20_%20Stage%20release%20in%20Artifactory%20_%20Build%20Project/12_Build%2C%20test%20and%20publish%20tag%20to%20Artifactory.txt)