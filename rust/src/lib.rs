use core::future::{Future, ready};

#[derive(Debug, uniffi::Object)]
pub struct Client(klip::Client);

#[derive(Debug, uniffi::Error)]
pub enum Error {
    Message(String),
}

impl core::fmt::Display for Error {
    fn fmt(&self, f: &mut core::fmt::Formatter<'_>) -> core::fmt::Result {
        match self {
            Self::Message(s) => write!(f, "{s}"),
        }
    }
}

impl From<klip::Error> for Error {
    fn from(v: klip::Error) -> Self {
        Self::Message(v.to_string())
    }
}

impl From<core::net::AddrParseError> for Error {
    fn from(v: core::net::AddrParseError) -> Self {
        Self::Message(v.to_string())
    }
}

macro_rules! array {
    ($key:ident) => {
        $key.try_into()
            .map_err(|_| Error::Message(format!("{} must be exactly 32 bytes", stringify!($key))))
    };
}

struct MockReader<'a> {
    bytes: &'a [u8],
    pos: usize,
}

impl klip::Reader for MockReader<'_> {
    fn read(&mut self, buf: &mut [u8]) -> impl Future<Output = std::io::Result<usize>> {
        let wanted = buf.len();
        let can_do = self.bytes.len() - self.pos;
        if can_do == 0 {
            return ready(Ok(0));
        }
        let n = wanted.min(can_do);
        buf[..n].copy_from_slice(&self.bytes[self.pos..(self.pos + n)]);
        self.pos += n;
        ready(Ok(n))
    }

    fn read_exact(&mut self, buf: &mut [u8]) -> impl Future<Output = std::io::Result<usize>> {
        let wanted = buf.len();
        let can_do = self.bytes.len() - self.pos;
        if wanted > can_do {
            return ready(Err(std::io::ErrorKind::UnexpectedEof.into()));
        }
        buf.copy_from_slice(&self.bytes[self.pos..(self.pos + wanted)]);
        self.pos += wanted;
        ready(Ok(wanted))
    }

    fn read_to_end(&mut self, buf: &mut Vec<u8>) -> impl Future<Output = std::io::Result<usize>> {
        if self.pos == self.bytes.len() {
            return ready(Ok(0));
        }
        let n = self.bytes.len() - self.pos;
        buf.extend_from_slice(&self.bytes[self.pos..]);
        self.pos = self.bytes.len();
        ready(Ok(n))
    }
}

struct MockWriter {
    buf: Vec<u8>,
}

impl klip::Writer for &mut MockWriter {
    fn write_all(&mut self, buf: &[u8]) -> impl Future<Output = std::io::Result<()>> {
        self.buf.extend_from_slice(buf);
        ready(Ok(()))
    }

    fn flush(&mut self) -> impl Future<Output = std::io::Result<()>> {
        ready(Ok(()))
    }
}

static LOGGER: std::sync::LazyLock<()> = std::sync::LazyLock::new(|| {
    android_logger::init_once(
        android_logger::Config::default().with_max_level(log::LevelFilter::Info),
    );
});

#[uniffi::export(async_runtime = "tokio")]
impl Client {
    #[uniffi::constructor]
    pub fn new(
        connect: &str,
        psk: &[u8],
        encrypt_sk: &[u8],
        sign_pk: &[u8],
        sign_sk: &[u8],
    ) -> Result<Self, Error> {
        let () = &*LOGGER;
        let c = klip::ClientBuilder::new()
            .addr(connect.parse()?)
            .psk(array!(psk)?)
            .encrypt_sk(array!(encrypt_sk)?)
            .sign_pk(array!(sign_pk)?)
            .sign_sk(array!(sign_sk)?)
            .build()
            .map_err(|_| Error::Message("sign_pk is not a valid Ed25519 public key".into()))?;
        Ok(Self(c))
    }

    pub async fn copy(&self, plain: &str) -> Result<(), Error> {
        self.0
            .copy(MockReader {
                bytes: plain.as_bytes(),
                pos: 0,
            })
            .await?;
        Ok(())
    }

    pub async fn paste(&self) -> Result<String, Error> {
        let mut wtr = MockWriter { buf: Vec::new() };
        self.0.paste(&mut wtr, false).await?;
        String::from_utf8(wtr.buf)
            .map_err(|_| Error::Message("The clipboard doesn't contain UTF-8 text".to_string()))
    }
}

uniffi::setup_scaffolding!();
