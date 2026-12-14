//! Scriptlet rule store and the injected page-side runtime.
//!
//! The runtime is a small, dependency-free JavaScript shim injected into
//! MITM'd HTML pages. It is adapted from BlockAds' GPL-3.0 scriptlet runtime
//! (same license as this project) and keeps the same six scriptlets so the
//! behaviour users see matches the reference implementation.

use std::collections::HashMap;

use diting_cosmetic_core::host::{normalize_host, query_escape};

pub const SCRIPTLET_PATH: &str = "/scriptlets.js";

pub const RUNTIME_JS: &str = r#"(function(){"use strict";
if(window.__diting_filter)return;
var ns=Object.create(null);

function getOwner(path){
  var parts=path.split(".");var owner=window;
  for(var i=0;i<parts.length-1;i++){
    if(owner==null)return null;
    owner=owner[parts[i]];
  }
  return owner==null?null:{owner:owner,prop:parts[parts.length-1]};
}

ns["set-constant"]=function(path,value){
  var o=getOwner(path);if(!o)return;
  var v=value;
  if(value==="true")v=true;else if(value==="false")v=false;
  else if(value==="null")v=null;else if(value==="undefined")v=undefined;
  else if(value==="noopFunc")v=function(){};
  else if(value==="trueFunc")v=function(){return true;};
  else if(value==="falseFunc")v=function(){return false;};
  else if(/^-?\d+(\.\d+)?$/.test(value))v=parseFloat(value);
  try{Object.defineProperty(o.owner,o.prop,{get:function(){return v;},set:function(){},configurable:false});}catch(e){}
};

ns["abort-on-property-read"]=function(path){
  var o=getOwner(path);if(!o)return;
  var msg="Aborted by DITING: read "+path;
  try{Object.defineProperty(o.owner,o.prop,{get:function(){throw new ReferenceError(msg);},configurable:false});}catch(e){}
};

ns["abort-on-property-write"]=function(path){
  var o=getOwner(path);if(!o)return;
  var msg="Aborted by DITING: write "+path;
  try{Object.defineProperty(o.owner,o.prop,{set:function(){throw new ReferenceError(msg);},configurable:false});}catch(e){}
};

ns["prevent-fetch"]=function(pattern){
  var rx=pattern?new RegExp(pattern.replace(/\*/g,".*")):/.*/;
  var orig=window.fetch;if(!orig)return;
  window.fetch=function(input){
    var url=typeof input==="string"?input:(input&&input.url)||"";
    if(rx.test(url))return Promise.resolve(new Response("",{status:200}));
    return orig.apply(this,arguments);
  };
};

ns["prevent-xhr"]=function(pattern){
  var rx=pattern?new RegExp(pattern.replace(/\*/g,".*")):/.*/;
  var X=window.XMLHttpRequest;if(!X||!X.prototype||!X.prototype.open)return;
  var origOpen=X.prototype.open;
  X.prototype.open=function(method,url){
    if(rx.test(String(url))){this.__ditingBlocked=true;return origOpen.call(this,method,"data:text/plain,");}
    return origOpen.apply(this,arguments);
  };
};

ns["noeval"]=function(){
  try{Object.defineProperty(window,"eval",{value:function(){throw new Error("eval blocked by DITING");},configurable:false});}catch(e){}
};

window.__diting_filter={
  loaded:true,
  version:"diting-scriptlets-1",
  invoke:function(name,args){
    var fn=ns[name];if(!fn)return;
    try{fn.apply(null,args||[]);}catch(e){}
  }
};
})();
"#;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ScriptletRule {
    pub domains: Vec<String>,
    pub name: String,
    pub args: Vec<String>,
    pub exception: bool,
}

#[derive(Debug, Default)]
pub struct ScriptletStore {
    all: Vec<ScriptletRule>,
    by_host: HashMap<String, Vec<ScriptletRule>>,
    exceptions: Vec<ScriptletRule>,
    exceptions_by_host: HashMap<String, Vec<ScriptletRule>>,
}

#[derive(serde::Deserialize)]
#[serde(rename_all = "camelCase")]
struct RawRule {
    #[serde(default)]
    domains: Vec<String>,
    #[serde(default)]
    name: String,
    #[serde(default)]
    args: Vec<String>,
    #[serde(default)]
    is_exception: bool,
}

impl ScriptletStore {
    pub fn from_json(payload: &str) -> Result<ScriptletStore, String> {
        if payload.trim().is_empty() {
            return Ok(ScriptletStore::default());
        }
        let raw: Vec<RawRule> = serde_json::from_str(payload)
            .map_err(|error| format!("SetScriptletRules: invalid JSON: {error}"))?;
        Ok(ScriptletStore::new(
            raw.into_iter()
                .map(|rule| ScriptletRule {
                    domains: rule
                        .domains
                        .into_iter()
                        .map(|domain| domain.trim().to_lowercase())
                        .filter(|domain| !domain.is_empty())
                        .collect(),
                    name: rule.name.trim().to_string(),
                    args: rule.args,
                    exception: rule.is_exception,
                })
                .collect(),
        ))
    }

    pub fn new(rules: Vec<ScriptletRule>) -> ScriptletStore {
        let mut store = ScriptletStore::default();
        for rule in rules {
            let positive: Vec<&String> = rule
                .domains
                .iter()
                .filter(|domain| !domain.starts_with('~'))
                .collect();
            if rule.exception {
                if positive.is_empty() {
                    store.exceptions.push(rule);
                } else {
                    for domain in positive {
                        store
                            .exceptions_by_host
                            .entry(domain.clone())
                            .or_default()
                            .push(rule.clone());
                    }
                }
                continue;
            }
            if positive.is_empty() {
                store.all.push(rule);
            } else {
                for domain in positive {
                    store
                        .by_host
                        .entry(domain.clone())
                        .or_default()
                        .push(rule.clone());
                }
            }
        }
        store
    }

    pub fn is_empty(&self) -> bool {
        self.all.is_empty()
            && self.by_host.is_empty()
            && self.exceptions.is_empty()
            && self.exceptions_by_host.is_empty()
    }

    pub fn has_rules_for(&self, host: &str) -> bool {
        !self.matches(host).is_empty()
    }

    pub fn invocations_js(&self, host: &str) -> String {
        let rules = self.matches(host);
        if rules.is_empty() {
            return String::new();
        }
        let mut body = String::from("(function(){var run=function(){\n");
        for rule in rules {
            let name = serde_json::to_string(&rule.name).unwrap_or_else(|_| "\"\"".into());
            let args = serde_json::to_string(&rule.args).unwrap_or_else(|_| "[]".into());
            body.push_str("window.__diting_filter.invoke(");
            body.push_str(&name);
            body.push(',');
            body.push_str(&args);
            body.push_str(");\n");
        }
        body.push_str(
            "};if(window.__diting_filter&&window.__diting_filter.loaded){run();}else{\
             var t=setInterval(function(){if(window.__diting_filter&&window.__diting_filter.loaded){\
             clearInterval(t);run();}},10);setTimeout(function(){clearInterval(t);},5000);}})();\n",
        );
        body
    }

    pub fn script_for(&self, host: &str) -> String {
        let invocations = self.invocations_js(host);
        if invocations.is_empty() {
            return String::new();
        }
        let mut out = String::with_capacity(RUNTIME_JS.len() + invocations.len());
        out.push_str(RUNTIME_JS);
        out.push_str(&invocations);
        out
    }

    fn matches(&self, host: &str) -> Vec<&ScriptletRule> {
        let host = normalize_host(host);
        if host.is_empty() {
            return Vec::new();
        }
        let mut exceptions: Vec<&ScriptletRule> = self
            .exceptions
            .iter()
            .filter(|rule| !negated_for(rule, &host))
            .collect();
        for (domain, rules) in &self.exceptions_by_host {
            if domain_matches(&host, domain) {
                exceptions.extend(rules.iter().filter(|rule| !negated_for(rule, &host)));
            }
        }

        let mut out = Vec::new();
        for rule in &self.all {
            if !negated_for(rule, &host) && !suppressed(rule, &exceptions) {
                out.push(rule);
            }
        }
        for (domain, rules) in &self.by_host {
            if !domain_matches(&host, domain) {
                continue;
            }
            for rule in rules {
                if !negated_for(rule, &host) && !suppressed(rule, &exceptions) {
                    out.push(rule);
                }
            }
        }
        out
    }
}

fn domain_matches(host: &str, domain: &str) -> bool {
    host == domain || host.ends_with(&format!(".{domain}"))
}

fn negated_for(rule: &ScriptletRule, host: &str) -> bool {
    rule.domains.iter().any(|domain| {
        domain
            .strip_prefix('~')
            .is_some_and(|bare| domain_matches(host, bare))
    })
}

fn suppressed(rule: &ScriptletRule, exceptions: &[&ScriptletRule]) -> bool {
    exceptions.iter().any(|exception| {
        if exception.name.is_empty() {
            return true;
        }
        if !exception.name.eq_ignore_ascii_case(&rule.name) {
            return false;
        }
        exception.args.is_empty() || exception.args == rule.args
    })
}

pub fn scriptlet_tag(host: &str, asset_host: &str) -> String {
    let normalized = normalize_host(host);
    let mut src = format!("https://{asset_host}{SCRIPTLET_PATH}");
    if !normalized.is_empty() {
        src.push_str("?h=");
        src.push_str(&query_escape(&normalized));
    }
    format!(r#"<script src="{src}"></script>"#)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn store() -> ScriptletStore {
        ScriptletStore::from_json(
            r#"[
                {"domains":["example.com"],"name":"set-constant","args":["foo","false"],"isException":false},
                {"domains":["example.com"],"name":"noeval","args":[],"isException":true},
                {"domains":[],"name":"abort-on-property-read","args":["ads"],"isException":false}
            ]"#,
        )
        .expect("valid payload")
    }

    #[test]
    fn rules_apply_to_subdomains_and_global_rules() {
        let store = store();
        let js = store.invocations_js("www.example.com");
        assert!(js.contains("set-constant"));
        assert!(!js.contains("noeval"), "exception suppresses the rule");
        assert!(js.contains("abort-on-property-read"));
    }

    #[test]
    fn an_empty_exception_disables_every_scriptlet_on_the_domain() {
        let store = ScriptletStore::from_json(
            r#"[{"domains":["example.com"],"name":"","args":[],"isException":true}]"#,
        )
        .expect("valid payload");
        assert!(store.invocations_js("example.com").is_empty());
    }

    #[test]
    fn the_script_tag_escapes_the_host() {
        assert_eq!(
            scriptlet_tag("a.example.com:443", "local.test"),
            r#"<script src="https://local.test/scriptlets.js?h=a.example.com"></script>"#
        );
    }
}
