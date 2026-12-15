import React, { useMemo, useState } from 'react';
import { Check, Copy, FileCode2, FolderOpen, Search } from 'lucide-react';
import { ANDROID_PROJECT_FILES, type AndroidSourceFile } from '../data/androidProject';

const CATEGORY_ORDER: AndroidSourceFile['category'][] = [
  'Gradle والإعدادات',
  'Manifest والموارد',
  'Room والتخزين المحلي',
  'Shizuku وماسح الكاش',
  'Accessibility و WorkManager',
  'واجهات Jetpack Compose',
];

export const SourceExplorer: React.FC = () => {
  const [selectedPath, setSelectedPath] = useState<string>(
    ANDROID_PROJECT_FILES.find((f) => f.path.endsWith('MainScreen.kt'))?.path ||
      ANDROID_PROJECT_FILES[0]?.path ||
      ''
  );
  const [query, setQuery] = useState('');
  const [copied, setCopied] = useState(false);

  const filteredFiles = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return ANDROID_PROJECT_FILES;
    return ANDROID_PROJECT_FILES.filter(
      (f) =>
        f.path.toLowerCase().includes(q) ||
        f.name.toLowerCase().includes(q) ||
        f.content.toLowerCase().includes(q)
    );
  }, [query]);

  const grouped = useMemo(() => {
    return CATEGORY_ORDER.map((category) => ({
      category,
      files: filteredFiles.filter((f) => f.category === category),
    })).filter((g) => g.files.length > 0);
  }, [filteredFiles]);

  const activeFile =
    ANDROID_PROJECT_FILES.find((f) => f.path === selectedPath) || filteredFiles[0];

  const handleCopy = async () => {
    if (!activeFile) return;
    await navigator.clipboard.writeText(activeFile.content);
    setCopied(true);
    window.setTimeout(() => setCopied(false), 1800);
  };

  const lines = useMemo(() => {
    return activeFile ? activeFile.content.split('\n') : [];
  }, [activeFile]);

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
      {/* File Tree Sidebar */}
      <aside className="lg:col-span-4 bg-white border border-slate-200 rounded-xl overflow-hidden">
        <div className="p-3.5 border-b border-slate-200">
          <div className="flex items-center justify-between mb-2.5">
            <span className="text-sm font-bold text-slate-900 flex items-center gap-2">
              <FolderOpen className="w-4 h-4 text-teal-700" />
              <span>ملفات المشروع ({ANDROID_PROJECT_FILES.length})</span>
            </span>
          </div>
          <div className="relative">
            <Search className="w-4 h-4 text-slate-400 absolute right-3 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="ابحث في Kotlin أو Gradle أو XML..."
              aria-label="بحث في ملفات المشروع"
              className="w-full pr-9 pl-3 py-2 text-xs bg-slate-50 border border-slate-200 rounded-lg focus:outline-none focus:border-teal-700"
            />
          </div>
        </div>

        <div className="max-h-[620px] overflow-y-auto p-2 space-y-4">
          {grouped.map((group) => (
            <div key={group.category}>
              <div className="px-2.5 py-1 text-[11px] font-semibold text-slate-500">
                {group.category}
              </div>
              <div className="space-y-0.5 mt-1">
                {group.files.map((file) => {
                  const isSelected = activeFile?.path === file.path;
                  return (
                    <button
                      key={file.path}
                      type="button"
                      onClick={() => setSelectedPath(file.path)}
                      className={`w-full text-right px-2.5 py-2 rounded-lg text-xs flex items-center gap-2 transition-colors ${
                        isSelected
                          ? 'bg-teal-50 text-teal-900 font-semibold'
                          : 'text-slate-700 hover:bg-slate-50'
                      }`}
                    >
                      <FileCode2
                        className={`w-3.5 h-3.5 shrink-0 ${
                          isSelected ? 'text-teal-700' : 'text-slate-400'
                        }`}
                      />
                      <span className="truncate font-mono" dir="ltr">
                        {group.category === 'Gradle والإعدادات' ? file.path : file.name}
                      </span>
                    </button>
                  );
                })}
              </div>
            </div>
          ))}
          {grouped.length === 0 && (
            <div className="p-6 text-center text-xs text-slate-500">
              لا توجد ملفات مطابقة للبحث.
            </div>
          )}
        </div>
      </aside>

      {/* Code Viewer */}
      <section className="lg:col-span-8 bg-white border border-slate-200 rounded-xl overflow-hidden">
        {activeFile ? (
          <>
            <div className="px-4 py-3 border-b border-slate-200 flex items-center justify-between gap-3 bg-slate-50">
              <div className="min-w-0">
                <div className="text-xs font-mono text-slate-800 truncate" dir="ltr">
                  {activeFile.path}
                </div>
                <div className="text-[11px] text-slate-500 mt-0.5 tabular-nums">
                  {lines.length} سطر · {activeFile.category}
                </div>
              </div>
              <button
                type="button"
                onClick={handleCopy}
                className="px-3 py-1.5 rounded-lg border border-slate-300 bg-white hover:bg-slate-50 text-xs font-medium text-slate-700 flex items-center gap-1.5 whitespace-nowrap shrink-0"
              >
                {copied ? (
                  <>
                    <Check className="w-3.5 h-3.5 text-teal-700" />
                    <span>تم النسخ</span>
                  </>
                ) : (
                  <>
                    <Copy className="w-3.5 h-3.5" />
                    <span>نسخ الكود</span>
                  </>
                )}
              </button>
            </div>

            <div
              className="bg-slate-950 text-slate-100 overflow-x-auto max-h-[620px] overflow-y-auto p-4 text-xs font-mono leading-relaxed"
              dir="ltr"
            >
              <table className="w-full border-collapse">
                <tbody>
                  {lines.map((line, idx) => (
                    <tr key={idx} className="hover:bg-slate-900/80">
                      <td className="select-none text-slate-600 pr-4 text-right align-top w-10 tabular-nums">
                        {idx + 1}
                      </td>
                      <td className="whitespace-pre text-slate-100">{line || ' '}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        ) : null}
      </section>
    </div>
  );
};
