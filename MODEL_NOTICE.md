# NSFW model notice

Image scanning uses the MobileNetV2 224x224 model from
https://github.com/GantMan/nsfw_model (release 1.2.0,
`mobilenet_v2_140_224/saved_model.tflite`), the model behind
nsfwjs. It classifies into five classes:
drawings, hentai, neutral, porn, sexy.
Committed base64-encoded in split parts under `app/model/`
(`nsfw5_model.tflite.b64.part1` .. `part8`) and decoded to
`app/src/main/assets/nsfw5_model.tflite` at build time by
`app/build.gradle.kts`.
SHA-256 of the decoded model:
`380f98f7685f9d8a386f8cc595b6dfcb972989aae3d1b8b270d3a4a5b96fab40`

The close-up face guard uses MediaPipe BlazeFace short-range
(`blaze_face_short_range.tflite`, Apache License 2.0,
https://developers.google.com/mediapipe), committed base64 under
`app/model/blazeface.tflite.b64` and decoded to
`app/src/main/assets/blazeface.tflite` at build time.

The models run entirely on-device; no image or data leaves the phone.

## License (nsfw_model, MIT)

Copyright (c) 2020 The nsfw_model Developers

Permission is hereby granted, free of charge, to any person obtaining
a copy of this software and associated documentation files (the
"Software"), to deal in the Software without restriction, including
without limitation the rights to use, copy, modify, merge, publish,
distribute, sublicense, and/or sell copies of the Software, and to
permit persons to whom the Software is furnished to do so, subject to
the following conditions:

The above copyright notice and this permission notice shall be
included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS
BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN
ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN
CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
