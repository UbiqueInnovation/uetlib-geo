# TAV1

A TAV file describes tile availability in a tile pyramid. It aims to efficiently encode which tiles are available to be
fetched by a map rendering engine.

## Wire format

The 12-byte header contains ASCII `TAV1` (4 bytes), `minZoom` (u8), `maxZoom` (u8, at most 30), flags (u8, zero),
reserved (u8, zero), and CRS (nonzero i32 little-endian).

The body is a depth-first bit stream, most-significant bit first, without field alignment; trailing bits in the final
byte are ignored.

| Code | Meaning                                                                                                                             |
|------|-------------------------------------------------------------------------------------------------------------------------------------|
| `00` | Tile and all descendants absent.                                                                                                    |
| `01` | Tile and all descendants through inclusive depth `M` present; `M` is the next 5 bits and must satisfy node level ≤ `M` ≤ `maxZoom`. |
| `10` | Tile present; four children follow in top-left, top-right, bottom-left, bottom-right order.                                         |
| `11` | Reserved.                                                                                                                           |

Reject invalid magic, nonzero flags or reserved byte, zero CRS, `minZoom > maxZoom`, `maxZoom > 30`, truncated fields,
invalid node depths, and reserved node codes.

## Conformance

`54 41 56 31 00 05 00 00 11 0F 00 00 91 25 11 00` describes CRS 3857,
maxZoom 5: root mixed, followed by depths 2 and 5, absent, then depth 2.
Expected present: `0/0/0`, `2/3/3`, `5/31/7`. Expected absent: `5/0/0`,
`1/0/1`, `2/0/2`.
