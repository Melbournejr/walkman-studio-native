# Device verification checklist

Use this checklist with an official signed APK. Record the exact app version, source commit, APK SHA-256, device model, Android build fingerprint, DAC model and test date. Host and Robolectric results do not substitute for these checks.

| Area | Procedure | Evidence to record | Status |
| --- | --- | --- | --- |
| Install and OTA | Install the current signed release, then update from the previous production release. Confirm package ID, higher version code, signer continuity, data retention and cancellation behavior. | APK hashes, signer fingerprint, install/update logs | Pending device run |
| Background playback | Play, lock the screen, switch apps, pause/resume, remove the task, test audio focus and reconnect the controller. Repeat after a long idle period with HyperOS battery settings unchanged, then with the documented battery exception if needed. | Player log, `dumpsys media_session`, observed interruptions | Pending device run |
| PCM USB route | With volume low, test WAV 16/44.1, FLAC 24/96 and FLAC 24/192. Record source depth, decoder format, AudioTrack format/rate/channels, routed device and mixer status. | Exported playback log and `dumpsys audio` / `dumpsys media.audio_flinger` | Pending device run |
| Route changes | Toggle USB mixer, Source Direct and EQ; switch to Bluetooth/speaker; unplug and reconnect the DAC; stop and restart the service. Confirm stale USB confirmation is cleared and normal playback remains available. | Playback log before/after each transition | Pending device run |
| Gapless DSP | Play two adjacent tracks with DSP enabled and EQ active. Include tracks with encoder delay metadata and compare against each track played alone. Listen for clicks or a changed opening transient. | Track formats/encoder delays, playback log, listening result | Pending device run |
| DSD conversion | Play representative DSD64/128/256 files through the PCM path. Confirm the UI reports DSD source and PCM decoder/output separately; do not interpret a DAC rate light as proof of bit-perfect data. | Exported log and DAC display photo if available | Pending device run |
| UI and accessibility | Check portrait/landscape navigation, artist browsing, sort selection, font size 100%/200%, TalkBack labels and touch targets on the target phone. | Screenshots plus issues by screen and font scale | Pending device run |

## Recording a result

For each row, replace `Pending device run` with `Pass`, `Fail` or `Not applicable`, and link a sanitized evidence bundle stored with the release review. Include steps to reproduce every failure. Keep user music paths and other private identifiers out of committed logs.
