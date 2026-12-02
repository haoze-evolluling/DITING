#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Command {
    Version,
    Run,
    Service(ServiceAction),
    PortCheck,
    Restore,
    ResetPassword(String),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ServiceAction {
    Install,
    Uninstall,
    Start,
    Stop,
    Restart,
}

impl ServiceAction {
    pub fn parse(text: &str) -> Option<Self> {
        match text {
            "install" => Some(Self::Install),
            "uninstall" => Some(Self::Uninstall),
            "start" => Some(Self::Start),
            "stop" => Some(Self::Stop),
            "restart" => Some(Self::Restart),
            _ => None,
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            Self::Install => "install",
            Self::Uninstall => "uninstall",
            Self::Start => "start",
            Self::Stop => "stop",
            Self::Restart => "restart",
        }
    }
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Cli {
    pub command: Command,
    pub config_path: String,
    pub dns_port: u16,
    pub web_port: u16,
    pub ipc_addr: String,
    pub token: String,
}

impl Command {
    fn default_command() -> Self {
        Self::Version
    }
}

impl Default for Command {
    fn default() -> Self {
        Self::default_command()
    }
}

pub fn parse<I, S>(args: I) -> Result<Cli, String>
where
    I: IntoIterator<Item = S>,
    S: Into<String>,
{
    let mut args = args.into_iter().map(Into::into).peekable();
    if args.peek().is_some() {
        args.next();
    }
    let mut cli = Cli::default();
    while let Some(arg) = args.next() {
        match arg.as_str() {
            "-v" | "--v" | "-version" | "--version" => cli.command = Command::Version,
            "-run" | "--run" => cli.command = Command::Run,
            "-check-ports" | "--check-ports" => cli.command = Command::PortCheck,
            "-restore" | "--restore" => cli.command = Command::Restore,
            "-reset-password" | "--reset-password" => {
                let password = args
                    .next()
                    .ok_or_else(|| "缺少 -reset-password 的新密码参数".to_string())?;
                if password.chars().count() < 4 {
                    return Err("新密码长度不能少于 4 位字符".to_string());
                }
                cli.command = Command::ResetPassword(password);
            }
            "-service" | "--service" => {
                let value = args
                    .next()
                    .ok_or_else(|| "缺少 -service 的取值".to_string())?;
                let action = ServiceAction::parse(&value)
                    .ok_or_else(|| format!("不支持的服务操作: {value}"))?;
                cli.command = Command::Service(action);
            }
            "-config" | "--config" => {
                cli.config_path = args
                    .next()
                    .ok_or_else(|| "缺少 -config 的取值".to_string())?;
            }
            "-port" | "--port" => {
                let value = args.next().ok_or_else(|| "缺少 -port 的取值".to_string())?;
                cli.dns_port = value
                    .parse::<u16>()
                    .map_err(|_| format!("无效的 -port 取值: {value}"))?;
            }
            "-web-port" | "--web-port" => {
                let value = args
                    .next()
                    .ok_or_else(|| "缺少 -web-port 的取值".to_string())?;
                cli.web_port = value
                    .parse::<u16>()
                    .map_err(|_| format!("无效的 -web-port 取值: {value}"))?;
            }
            "-ipc-addr" | "--ipc-addr" => {
                cli.ipc_addr = args
                    .next()
                    .ok_or_else(|| "缺少 -ipc-addr 的取值".to_string())?;
            }
            "-token" | "--token" => {
                cli.token = args
                    .next()
                    .ok_or_else(|| "缺少 -token 的取值".to_string())?;
            }
            // 旧版自启注册表项遗留参数：等价于后台启动。
            "-minimized" | "--minimized" => {
                if cli.command == Command::Version {
                    cli.command = Command::Run;
                }
            }
            other => return Err(format!("未知参数: {other}")),
        }
    }
    Ok(cli)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_run_with_overrides() {
        let cli = parse([
            "diting-service",
            "-run",
            "-port",
            "5353",
            "-web-port",
            "15355",
            "-ipc-addr",
            "127.0.0.1:15354",
            "-config",
            "C:/tmp/config.json",
            "-token",
            "secret",
        ])
        .unwrap();
        assert_eq!(cli.command, Command::Run);
        assert_eq!(cli.dns_port, 5353);
        assert_eq!(cli.web_port, 15355);
        assert_eq!(cli.ipc_addr, "127.0.0.1:15354");
        assert_eq!(cli.config_path, "C:/tmp/config.json");
        assert_eq!(cli.token, "secret");
    }

    #[test]
    fn minimized_is_a_legacy_run_alias() {
        assert_eq!(parse(["svc", "--minimized"]).unwrap().command, Command::Run);
        assert_eq!(
            parse(["svc", "-run", "--minimized"]).unwrap().command,
            Command::Run
        );
    }

    #[test]
    fn service_actions_and_errors() {
        assert_eq!(
            parse(["svc", "-service", "install"]).unwrap().command,
            Command::Service(ServiceAction::Install)
        );
        assert!(parse(["svc", "-service", "bogus"]).is_err());
        assert!(parse(["svc", "-port", "not-a-number"]).is_err());
        assert!(parse(["svc", "--unknown"]).is_err());
    }

    #[test]
    fn no_arguments_prints_version() {
        assert_eq!(parse(["svc"]).unwrap().command, Command::Version);
    }

    #[test]
    fn parses_reset_password_and_validates_length() {
        assert_eq!(
            parse(["svc", "-reset-password", "newpass"])
                .unwrap()
                .command,
            Command::ResetPassword("newpass".to_string())
        );
        assert!(parse(["svc", "-reset-password"]).is_err());
        assert!(parse(["svc", "-reset-password", "abc"]).is_err());
    }
}
