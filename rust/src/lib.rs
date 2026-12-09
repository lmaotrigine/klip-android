#[derive(Debug, uniffi::Error)]
#[uniffi(flat_error)]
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

#[derive(Debug, uniffi::Object)]
pub struct Client(klip::Client);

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
        android_logger::init_once(
            android_logger::Config::default().with_max_level(log::LevelFilter::Info),
        );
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
        self.0.copy(plain.as_bytes()).await?;
        Ok(())
    }

    pub async fn paste(&self) -> Result<String, Error> {
        let mut buf = Vec::new();
        self.0.paste(&mut buf, false).await?;
        String::from_utf8(buf)
            .map_err(|_| Error::Message("The clipboard doesn't contain UTF-8 text".to_string()))
    }
}

uniffi::setup_scaffolding!();
