# klip for Android

[![builds.sr.ht status](https://builds.sr.ht/~lmaotrigine/klip-android.svg)](https://builds.sr.ht/~lmaotrigine/klip-android?)

This is a pretty silly app that implements a subset of the
[klip](https://github.com/lmaotrigine/klip) protocol. It was initially made in
order to avoid entering long passphrases on smart TVs, but it can be used to
send and receive arbitrary text in much the same way as the klip client.
Emphasis on **text** here, because while the protocol doesn't care about the
contents being transmitted, it is a [weirdly involved
process][android-clipboard] on Android, perhaps for good reason. Also, most of
the time, you are only pasting from the clipboard in text input fields. Since
this still uses the rust library to actually perform klip operations, "text"
means valid UTF-8.

## Should I use this?

**Probably not**. I imagine the use case this was made for is pretty niche. You
*could* consider trying this out if:

- You rotate credentials for streaming services and whatnot on a regular basis
  and want to make it easier for people you share them with[^1].
- You use KDE Connect or similar for no reason other than the shared clipboard
  functionality.

Even so, you might not want to use this as it is because it's probably not the
best made app there is. It was developed entirely without Android Studio
because I like my RAM (and even if I didn't, it can only run for about 30
minutes before my system freezes up and starts screaming for help), so I had to
navigate all the tedium and idiosyncrasies of this process without a nice GUI
to keep this clusterfuck out of sight. And this is the project I used to learn
Kotlin in the first place, so it's not much more than functional[^2].

## I want to anyway. How?

You will have to build it yourself. The easiest way is with Nix, which is the
only prerequisite.

```console
$ nix develop .#full
$ just build
```

Run `just` by itself, or inspect the Justfile for other useful commands.

Getting set up without Nix is a bit involved. You will need JDK 17 or later,
and the Android components (SDK, NDK, build tools, and platform tools). For
best results, use the versions specified in `flake.nix`. An example for Debian
can be found in `.builds/build.sh`.

To build the Rust library and generate bindings, you will need the latest
stable Rust toolchain, with the Android targets installed. If you use `rustup`,
it will automatically download the right toolchain and targets as specified in
`rust-toolchain.toml`. You will also have to configure Cargo to use the
ABI-specific `clang` provided by the Android NDK as a linker driver. You can
look at `flake.nix` and find the paths relative to your NDK root. See the
[Cargo documentation][cargo-linker] for details. Gradle is configured to run
the appropriate Cargo commands when needed.

```console
$ ./gradlew assembleDebug
```

### Configuration

This app expects the klip configuration to be JSON instead of TOML. This was
done because it is [the only serialization format with stable first-party
support][kotlinx-serialization]. The fields and the formatting is identical so
all you have to do is convert your client configuration directly to JSON. One
way to do this is using `jq` and a wrapper for this is present in
`scripts/toml2json`.

## I see a bug

Send an email to [klip-devel](https://lists.sr.ht/~lmaotrigine/klip-devel). If
you know how to fix it, a patch would be appreciated.

## I would like it to do...

This project is passively maintained. For the most part, I will only be updating
dependencies occasionally. I will not entertain feature requests unless it is
something I personally find value in. You are encouraged to fork, or otherwise
develop your own solution.

[^1]: Not all services are predatory control freaks like Netflix. Some do
    [encourage password sharing][dropout]

[^2]: If you are an Android developer and have some time on your hands,
    consider helping me improve. I would greatly appreciate the learning
    opportunity :)

[android-clipboard]: https://developer.android.com/develop/ui/compose/touch-input/copy-and-paste#work_with_rich_content
[dropout]: https://watch.dropout.tv/tos#:~:text=You%20may%20share%20your%20Account%20login%20or%20password%20with%20anyone%2C%20provided%20that%20you%20are%20responsible%20for%20all%20activities%20that%20occur%20under%20your%20Account%2E
[cargo-linker]: https://doc.rust-lang.org/cargo/reference/config.html#targettuplelinker
[kotlinx-serialization]: https://kotlinlang.org/docs/serialization.html#supported-serialization-formats
