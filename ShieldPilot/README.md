# ShieldPilot

A clean-room combined app inspired by the two supplied APKs:

- **RedirectBlocker-style DNS filtering:** local Android VPN, editable domain denylist, DNS NXDOMAIN-style replies for matching names.
- **GemPilot-style visible UI helper:** optional Accessibility Service that taps clearly labelled reward/continue buttons and dismisses clearly labelled ad-close/skip buttons. Optional package-name targeting.

## Build with GitHub Actions
1. Create a new GitHub repository and upload this project.
2. Push to `main` (or open Actions → Build Android APK → Run workflow).
3. Download the `ShieldPilot-debug-apk` artifact from the workflow run.
4. Install the APK. Android will ask permission before starting the local VPN.

## First run
- Add domains such as `ads.example.com` one per line and save.
- Tap **Start / stop DNS protection**, then approve Android's VPN prompt.
- For the screen helper, set an optional package name, enable the toggle, then open Android Accessibility settings and enable **ShieldPilot Automation**.

## Important limitations
- This is a new implementation, not a decompile/repack of either APK. Original app source and exact internal behaviour cannot be recovered from APK strings alone.
- DNS filtering handles IPv4 UDP DNS requests on port 53. It does not filter encrypted DNS (DoH/DoT), IPv6 DNS, or non-DNS redirect mechanisms. A VPN app may conflict with another VPN.
- Accessibility automation is intentionally conservative: it only clicks visible text matching the small allowlist. It does not solve questions, click arbitrary answers, bypass security prompts, or interact with payments/login screens.
- The DNS tunnel is a minimal prototype. Test carefully; if DNS does not work on a device/network, stop the VPN to restore normal connectivity.
