# Benchmark results
Warm-up runs: 2, timed runs: 5 (median reported)

### Routing (N = nodes; E is about 3N)
| N (nodes) | E | baseline O(V^2+E) ms | Heap Dijkstra ms | speedup | dist check | mem delta baseline MB | mem delta actual MB |
|---:|---:|---:|---:|---:|:---|---:|---:|
| 1,000 | 3,000 | 2.337 | 0.599 | 3.90x | OK checksum=29134 | 0.07 | 0.09 |
| 2,000 | 6,000 | 2.649 | 0.369 | 7.17x | OK checksum=82039 | 0.15 | 0.28 |
| 5,000 | 15,000 | 15.168 | 1.045 | 14.52x | OK checksum=169808 | 0.36 | 0.71 |
| 10,000 | 30,000 | 71.933 | 2.041 | 35.24x | OK checksum=443220 | 0.72 | 1.41 |
| 20,000 | 60,000 | 711.264 | 4.958 | 143.45x | OK checksum=860478 | 1.45 | 2.82 |

### Incident queue (N = requests; insert-all then extract-all)
| N (requests) | baseline unsorted-array ms | Heap ms | speedup | order check | mem delta baseline MB | mem delta actual MB |
|---:|---:|---:|---:|:---|---:|---:|
| 1,000 | 0.419 | 0.186 | 2.25x | OK checksum=-811525875,count=1000 | 0.01 | 0.00 |
| 5,000 | 8.311 | 1.085 | 7.66x | OK checksum=-1434543187,count=5000 | 0.06 | 0.03 |
| 10,000 | 29.596 | 1.821 | 16.26x | OK checksum=-3409263350,count=10000 | 0.11 | 0.06 |
| 20,000 | 122.525 | 3.885 | 31.54x | OK checksum=5018715414,count=20000 | 0.23 | 0.13 |
| 50,000 | 7185.472 | 10.524 | 682.75x | OK checksum=-6666657468,count=50000 | 0.57 | 0.25 |

### Lookup (N = entities; 10,000 lookups per run)
| N (entities) | lookups | baseline lookup ms | HashTable lookup ms | speedup | baseline build ms | HashTable build ms | lookup check | mem delta baseline MB | mem delta actual MB |
|---:|---:|---:|---:|---:|---:|---:|:---|---:|---:|
| 1,000 | 10,000 | 1.222 | 0.472 | 2.59x | 0.023 | 0.046 | OK checksum=3976011 | 0.01 | 0.04 |
| 5,000 | 10,000 | 4.443 | 0.097 | 45.61x | 0.109 | 0.214 | OK checksum=19967040 | 0.04 | 0.22 |
| 10,000 | 10,000 | 8.540 | 0.141 | 60.74x | 0.059 | 0.150 | OK checksum=40025927 | 0.08 | 0.44 |
| 50,000 | 10,000 | 52.770 | 0.073 | 721.89x | 0.226 | 1.275 | OK checksum=199567642 | 0.38 | 2.91 |
| 100,000 | 10,000 | 110.857 | 0.065 | 1702.87x | 0.250 | 2.711 | OK checksum=402140084 | 0.76 | 5.81 |

Checksum sink: -100202788949
