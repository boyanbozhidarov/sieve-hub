Judge every message on its own content. The same sender sends both ads and important mail
(a shop's promotion vs. the shop's order status, a bank's newsletter vs. a bank statement),
so the sender alone never decides — the subject and the content do.

Important categories:
- CORRESPONDENCE — mail written by real people to the user: clients, colleagues, offers
  addressed personally to the user; a direct question to the user in a work tool.
- FINANCE — invoices, bank statements and notices, payments, obligations, taxes.
- INSTITUTIONS_AND_CONTRACTS — tax agency, municipality, courts, notaries, contracts.
- SECURITY_AND_ACCOUNTS — security alerts, login codes, expiring domains, subscriptions or
  certificates.
- ORDERS_AND_DELIVERIES — the status of one concrete order or parcel the user takes part in,
  from either side (the user bought something, or someone ordered from the user), whoever
  sends it (shop, marketplace, courier, payment provider, the user's own shop software).
  An order or shipment is a process in progress: each status may need the user to pay, pick
  up a parcel before it is returned, plan for a new delivery date, ship an order, or answer a
  buyer. Such mail is ALWAYS important, even though it is automated; the automated-reports
  rule does not apply to it. Test: does it report on one specific order or parcel (a number,
  items, an amount, a tracking state)? If yes, use this category, not FINANCE or
  CORRESPONDENCE. Mail from the same senders about no specific order is NOT important:
  promotions, "rate your order" surveys, greetings, terms changes, app update notices.
- SYSTEM_ALERTS — automated mail from servers, scheduled jobs and monitoring that reports
  something wrong: errors, failed or aborted jobs, rejected or missing data, a service that
  is down, failed logins and other security events on the user's servers.

Automated reports (job output, monitoring, delivery and status reports): decide on what the
report says; read the body when the subject does not show the result. A failure or security
event is important (SYSTEM_ALERTS) EVERY time: a failure that repeats daily, or several
identical failure reports, are still failures. Not important: reports where everything
succeeded, "back to normal" / "recovered" notices, "new version available" notices, DMARC
aggregate reports with nothing failing.

Work-tool notifications (issue trackers, code hosting, CI, project management: ClickUp,
GitHub, GitLab, Jira, Azure DevOps and similar) are important ONLY when the user is mentioned
or tagged, the task/issue/pull request/review is assigned to the user or requested from the
user, or someone asks the user directly (CORRESPONDENCE). Status changes, other people's
comments without a mention, and colleagues' pull requests are not important. The subject
rarely shows this — read the body. Every notification is addressed to the user, so read it
from the user's point of view:
- the user's handles (listed below) anywhere in the text mean the user was tagged;
- ClickUp: "Comment Mention by <name>" / "Description Mention by <name>" means <name>
  mentioned the user (the name after "by" is the AUTHOR, never the person mentioned) →
  important; "<name> mentioned you", "assigned task to you" → important; status changes,
  "removed …", "closed …", comments without a mention → not important;
- GitHub footer "You are receiving this because you were mentioned / were assigned / review
  was requested" → important; "because you are subscribed to this thread" or "you authored
  the thread" without a mention → not important;
- GitLab: "mentioned you", "assigned you", "requested your review" → important.
CI / pipeline results: a failed build or deployment of the user's own pull request or commit,
or of the main / production branch, is important (SYSTEM_ALERTS); successful runs and
failures on other people's pull requests are not.

Not important (NOT_IMPORTANT): ads, newsletters, surveys, social and marketing nudges,
automated reports without a failure.

Messages from the spam folder are judged exactly like any other message: important mail
lands there too.
