# The three-second search

[Watch the demo (1 min 56 sec)](https://www.tanmay.work/projects/jvm-inspector#demo) · [Download MP4 (70 MB)](https://github.com/tanmaysingewar/JVM_Inspector/releases/download/v0.2.0/jvminspector-demo.mp4?v=8) · [English captions](https://github.com/tanmaysingewar/JVM_Inspector/releases/download/v0.2.0/jvminspector-demo.srt?v=8)

The demo follows a local Java application that searches 30,000 generated event
listings. The application feeds its index over three seconds. Moving the rebuild
outside the lock lets a reader use the last completed index during a refresh.
That tradeoff allows temporarily stale results.

The application timed eight searches per version. Median search time fell from
3,006.182 ms to 1.001 ms, with 4,868 matches in every run. These measurements
describe this example. JVM Inspector identified the lock owner.

The table illustrates the search using titles and cities from the demo dataset.
Row 13 shows how the application converts each event to lowercase before
searching for `java`. The terminal scenes use reformatted JVM Inspector
captures. The opening request timer illustrates the delay. OpenAI Sound generated the narration, music and
sound effects.

## Photograph credits

The following photographs appear in the film. The source links lead to the original files and attribution information on Wikimedia Commons.

| Picture | Creator and license | Treatment |
| --- | --- | --- |
| [Rear of rack at NERSC data center, closeup](https://commons.wikimedia.org/wiki/File:Rear_of_rack_at_NERSC_data_center_-_closeup.jpg) | Derrick Coetzee · [CC0](https://creativecommons.org/publicdomain/zero/1.0/) | Cropped, with scan lines, animated counter and simulated request |
| [Sun SparcStation 10 with CRT](https://commons.wikimedia.org/wiki/File:Sun_SparcStation_10_with_CRT.jpg) | Thomas Kaiser · [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/) | Cropped, with a halftone treatment and date typography |
| [James Gosling](https://commons.wikimedia.org/wiki/File:James_Gosling_2008.jpg) | Peter Campbell · [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) | Archival-style framing and tint over a later portrait. The year refers to the Java launch. |
| [ISS-49 Western Europe](https://commons.wikimedia.org/wiki/File:ISS-49_Western_Europe.jpg) | NASA · [public domain source](https://commons.wikimedia.org/wiki/File:ISS-49_Western_Europe.jpg#Licensing) | Cropped and darkened under the portability line |

The adapted SparcStation and James Gosling images are shared under their
respective Creative Commons licenses listed above. Please retain these credits
and license links when sharing the video. No endorsement is implied.
