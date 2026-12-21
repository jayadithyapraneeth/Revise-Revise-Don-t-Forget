/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import { BookOpen, CalendarClock, Cpu, FolderGit2, Lock, ShieldCheck } from 'lucide-react';

const scheduleRows = [
  { exposure: 'Exposure 1 — Initial Study', day: 'Day 1', offset: '+0 days' },
  { exposure: 'Exposure 2 — 1st Revision', day: 'Day 3', offset: '+2 days' },
  { exposure: 'Exposure 3 — 2nd Revision', day: 'Day 7', offset: '+6 days (+4 after 1st)' },
  { exposure: 'Exposure 4 — 3rd Revision', day: 'Day 14', offset: '+13 days (+7 after 2nd)' },
];

const repoLayout = [
  {
    path: 'original/',
    tag: 'READ-ONLY',
    detail: '74 exported Java + XML Views MVP files preserved verbatim with SHA-256 checksums.',
  },
  {
    path: 'enhanced/',
    tag: 'INDEPENDENT',
    detail: 'Standalone Kotlin + Jetpack Compose + Room + WorkManager Android Studio project (com.reviserevise.enhanced).',
  },
  {
    path: 'documentation/',
    tag: 'AUTHORITATIVE',
    detail: 'Technical analysis, history, roadmap, architecture, changelog, and SHA-256 manifest.',
  },
  {
    path: 'README.md & .gitignore',
    tag: 'PRIVATE • NO LICENSE',
    detail: 'Excludes build outputs, google-services.json, local.properties, keystores, and .gguf binaries.',
  },
];

export default function App() {
  return (
    <main className="min-h-screen bg-[#f6f7f9] text-[#141a24] px-6 py-10 md:py-14">
      <div className="mx-auto max-w-4xl space-y-8">
        <header className="space-y-3 border-b border-[#dde3ec] pb-6">
          <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-[#1e4e79]">
            <FolderGit2 className="h-4 w-4" />
            <span>Revise-Revise-Don&apos;t-Forget Repository</span>
          </div>
          <h1 className="text-3xl font-bold tracking-tight text-[#0f172a] md:text-4xl">
            Revise &amp; Revise – Don&apos;t Forget
          </h1>
          <p className="max-w-2xl text-sm leading-relaxed text-[#475569]">
            Two independent Android Studio projects coexisting in one private repository: your
            preserved original Java/Views MVP and its offline-first Kotlin/Compose successor.
          </p>
        </header>

        <section className="grid gap-4 md:grid-cols-2">
          <div className="rounded-xl border border-[#dde3ec] bg-white p-5">
            <div className="mb-3 flex items-center gap-2 text-sm font-semibold text-[#1e4e79]">
              <ShieldCheck className="h-4 w-4" />
              <span>Preservation Verified</span>
            </div>
            <p className="text-sm text-[#334155]">
              All 74 exported files are stored unmodified inside <code className="rounded bg-[#eef2f6] px-1.5 py-0.5 text-xs">original/</code> and verified against{' '}
              <code className="rounded bg-[#eef2f6] px-1.5 py-0.5 text-xs">documentation/ORIGINAL_CHECKSUMS.sha256</code>.
            </p>
          </div>

          <div className="rounded-xl border border-[#dde3ec] bg-white p-5">
            <div className="mb-3 flex items-center gap-2 text-sm font-semibold text-[#2b6e63]">
              <Cpu className="h-4 w-4" />
              <span>Local-First + Optional Cloud AI Offload</span>
            </div>
            <p className="text-sm text-[#334155]">
              Works fully offline on-device by default. An optional HTTPS remote server provider is
              architected purely for lower-latency AI compute offload—no cloud server or auth required.
            </p>
          </div>
        </section>

        <section className="rounded-xl border border-[#dde3ec] bg-white p-5">
          <div className="mb-4 flex items-center gap-2 text-sm font-semibold text-[#0f172a]">
            <CalendarClock className="h-4 w-4 text-[#1e4e79]" />
            <span>Preserved Spaced-Repetition Schedule (Original Inclusive Offsets)</span>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead>
                <tr className="border-b border-[#e5eaf0] text-xs uppercase tracking-wide text-[#64748b]">
                  <th className="py-2 pr-4 font-medium">Exposure</th>
                  <th className="py-2 pr-4 font-medium">Day</th>
                  <th className="py-2 font-medium">Offset from Study Date</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#eef2f6]">
                {scheduleRows.map((row) => (
                  <tr key={row.day}>
                    <td className="py-2.5 pr-4 font-medium text-[#1e293b]">{row.exposure}</td>
                    <td className="py-2.5 pr-4 font-mono text-xs text-[#1e4e79]">{row.day}</td>
                    <td className="py-2.5 font-mono text-xs text-[#475569]">{row.offset}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>

        <section className="rounded-xl border border-[#dde3ec] bg-white p-5">
          <div className="mb-4 flex items-center gap-2 text-sm font-semibold text-[#0f172a]">
            <BookOpen className="h-4 w-4 text-[#1e4e79]" />
            <span>Repository Structure</span>
          </div>
          <div className="divide-y divide-[#eef2f6]">
            {repoLayout.map((item) => (
              <div key={item.path} className="flex flex-col gap-1 py-3 md:flex-row md:items-center md:justify-between">
                <div className="space-y-0.5">
                  <code className="text-sm font-semibold text-[#0f172a]">{item.path}</code>
                  <p className="text-xs text-[#475569]">{item.detail}</p>
                </div>
                <span className="text-[11px] font-semibold uppercase tracking-wider text-[#1e4e79]">
                  {item.tag}
                </span>
              </div>
            ))}
          </div>
        </section>

        <footer className="flex items-center justify-between border-t border-[#dde3ec] pt-4 text-xs text-[#64748b]">
          <span className="inline-flex items-center gap-1.5">
            <Lock className="h-3.5 w-3.5" />
            Private repository • No license specified yet
          </span>
          <span>Android builds &amp; JUnit tests run locally in Android Studio / CI</span>
        </footer>
      </div>
    </main>
  );
}
