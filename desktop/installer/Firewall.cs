// Windows Firewall, for StormLight's own Java (runtime\bin\javaw.exe) and nothing else: headsets and phones in the
// house, and friends in a room, can only reach this PC through it. Anyone may look at the rules, but only an
// administrator may change them, so Windows asks each time. In StormLight.exe and the setup.
using System;
using System.Collections.Generic;
using System.ComponentModel;
using System.Diagnostics;
using System.IO;
using System.Security.Principal;

static class Firewall {
  /** What "StormLight.exe --firewall ..." ends with. Firewall.kt has the same numbers. */
  public const int On = 0, Off = 1, Blocked = 2, Declined = 3, Failed = 4;

  const int Tcp = 6, Udp = 17, Any = 256, Inbound = 1, Block = 0, Allow = 1, Private = 2, HomeAndWork = 3;

  static string Program(string folder) {
    return Path.GetFullPath(Path.Combine(folder, @"runtime\bin\javaw.exe"));
  }

  static dynamic Rules() {
    dynamic policy = Activator.CreateInstance(Type.GetTypeFromProgID("HNetCfg.FwPolicy2", true));
    return policy.Rules;
  }

  /** The rules about what comes in to the StormLight in [folder], whoever made them. */
  static List<dynamic> Own(dynamic rules, string folder) {
    List<dynamic> own = new List<dynamic>();
    string program = Program(folder);
    foreach (dynamic rule in rules) {
      string about = rule.ApplicationName as string;
      if (string.IsNullOrEmpty(about) || (int) rule.Direction != Inbound) continue;
      if (string.Equals(Environment.ExpandEnvironmentVariables(about), program, StringComparison.OrdinalIgnoreCase)) own.Add(rule);
    }
    return own;
  }

  static bool Counts(dynamic rule, int action, int protocol) {
    int about = (int) rule.Protocol;
    return (bool) rule.Enabled && (int) rule.Action == action && ((int) rule.Profiles & Private) != 0 && (about == protocol || about == Any);
  }

  static bool Lets(List<dynamic> own, int protocol) {
    foreach (dynamic rule in own) {
      if (!Counts(rule, Allow, protocol)) continue;
      string ports = (int) rule.Protocol == Any ? "*" : rule.LocalPorts as string;
      if (string.IsNullOrEmpty(ports) || ports == "*") return true;
    }
    return false;
  }

  /** A rule that blocks wins over any that allow. Windows makes one when its own question is closed or answered with no. */
  static int State(List<dynamic> own) {
    foreach (dynamic rule in own) if (Counts(rule, Block, Tcp) || Counts(rule, Block, Udp)) return Blocked;
    return Lets(own, Tcp) && Lets(own, Udp) ? On : Off;
  }

  /** How it is on private networks for the StormLight in [folder]. */
  public static int State(string folder) {
    try {
      return State(Own(Rules(), folder));
    } catch (Exception) {
      return Failed;
    }
  }

  static bool Administrator {
    get { return new WindowsPrincipal(WindowsIdentity.GetCurrent()).IsInRole(WindowsBuiltInRole.Administrator); }
  }

  /** Lets others in to the StormLight in [folder], or no longer. Has [exe], its StormLight.exe, ask Windows first where that's needed. */
  public static int Set(string exe, bool on) {
    string folder = Path.GetDirectoryName(Path.GetFullPath(exe));
    int now = State(folder);
    if (now == (on ? On : Off)) return now;
    try {
      if (Administrator) return Change(folder, on);
      ProcessStartInfo start = new ProcessStartInfo(exe, "--firewall " + (on ? "on" : "off"));
      start.Verb = "runas";
      start.UseShellExecute = true;
      start.WorkingDirectory = folder;
      using (Process asked = Process.Start(start)) {
        asked.WaitForExit();
        return asked.ExitCode;
      }
    } catch (Win32Exception e) {
      return e.NativeErrorCode == 1223 ? Declined : Failed; // 1223: the person said no.
    } catch (Exception) {
      return Failed;
    }
  }

  static int Change(string folder, bool on) {
    dynamic rules = Rules();
    foreach (dynamic rule in Own(rules, folder)) if (!on || (int) rule.Action == Block) Remove(rules, rule);
    if (on) {
      List<dynamic> left = Own(rules, folder);
      // Friends may come by way of a router, from anywhere. The rest is only ever between devices in the house.
      if (!Lets(left, Tcp)) Add(rules, folder, "rooms", Tcp, "*", "Friends in a room this PC hosts or passes on.");
      if (!Lets(left, Udp)) Add(rules, folder, "devices", Udp, "LocalSubnet", "Headsets, phones and media servers in the house.");
    }
    return State(Own(rules, folder));
  }

  static void Add(dynamic rules, string folder, string part, int protocol, string from, string about) {
    dynamic rule = Activator.CreateInstance(Type.GetTypeFromProgID("HNetCfg.FWRule", true));
    rule.Name = AppVersion.Name + " (" + part + ")";
    rule.Description = about + " Made by " + AppVersion.Name + ".";
    rule.Grouping = AppVersion.Name;
    rule.ApplicationName = Program(folder);
    rule.Protocol = protocol;
    rule.RemoteAddresses = from;
    rule.Direction = Inbound;
    rule.Action = Allow;
    rule.Profiles = HomeAndWork; // Never on a public network.
    rule.Enabled = true;
    rules.Add(rule);
  }

  /** Rules are removed by name, and Windows names its own just "javaw.exe", as it does every other Java program's: so this one gets a name only it has first. */
  static void Remove(dynamic rules, dynamic rule) {
    string name = AppVersion.Name + " " + Guid.NewGuid();
    rule.Name = name;
    rules.Remove(name);
  }

  /** "--firewall on", "off", or anything else to only look. */
  public static int Run(string exe, string what) {
    if (what == "on" || what == "off") return Set(exe, what == "on");
    return State(Path.GetDirectoryName(Path.GetFullPath(exe)));
  }
}
