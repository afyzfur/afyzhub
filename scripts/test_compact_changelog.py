import unittest
from compact_changelog import compact
from extract_changelog import extract

class CompactNotesTest(unittest.TestCase):
    def notes(self, body):
        return '# 更新日志\n## v1-dev\n' + body + '\n## v0-dev\n\nOld history stays exactly as written.\n'

    def test_merges_same_topic_newest_first(self):
        result = compact(self.notes('- **界面**：新版样式\n- **网络**：重试\n- **界面**：旧调试过程\n'))
        self.assertIn('新版样式', result)
        self.assertNotIn('旧调试过程', result)
        self.assertIn('**网络**', result)

    def test_exact_duplicate_deduplication(self):
        self.assertEqual(1, compact(self.notes('- 修复兼容\n- 修复兼容\n')).count('- 修复兼容'))

    def test_idempotent(self):
        result = compact(self.notes('- **界面**：保留最新变化\n'))
        self.assertEqual(result, compact(result))

    def test_history_untouched(self):
        original = self.notes('- 正文\n')
        self.assertEqual(original.split('## v0-dev')[1], compact(original).split('## v0-dev')[1])

    def test_does_not_silently_truncate_facts(self):
        with self.assertRaises(ValueError):
            compact(self.notes('- ' + '长' * 151))
        with self.assertRaises(ValueError):
            compact(self.notes('\n'.join('- 条目' + str(i) for i in range(13))))

    def test_prose_requires_explicit_merge(self):
        with self.assertRaises(ValueError):
            compact(self.notes('不能被偷偷删除的说明'))

    def test_extract_matches_shared_canonical_body(self):
        result = compact(self.notes('- **界面**：新样式\n'))
        self.assertEqual('### 本版摘要\n- **界面**：新样式', extract('v1-dev', result))
        self.assertEqual(extract('v1-dev', result), extract('1-dev', result))

if __name__ == '__main__':
    unittest.main()