import sys
from pathlib import Path
import unittest
# The real file can be imported after this note is materialized.
sys.path.insert(0, str(Path(__file__).parent))
from buddy_android_local_proxy import valid_target, port

class TestLocalOnlyGateway(unittest.TestCase):
    def test_required_routes(self):
        for method, path in [
            ("POST", "/auth/v1/token?grant_type=password"),
            ("GET", "/auth/v1/user"),
            ("GET", "/rest/v1/profiles?select=student_id&student_id=eq.12345678"),
            ("POST", "/functions/v1/student-assistant?documentCitations=1"),
            ("POST", "/auth/v1/logout"),
        ]:
            self.assertTrue(valid_target(method, path))

    def test_reject_absolute_or_admin(self):
        for method, path in [
            ("GET", "https://prod.supabase.co/rest/v1/profiles"),
            ("POST", "//prod.supabase.co/functions/v1/student-assistant"),
            ("POST", "/auth/v1/admin/users"),
            ("POST", "/rest/v1/profiles"),
            ("GET", "/storage/v1/object/private"),
            ("POST", "/functions/v1/student-assistant/../admin"),
            ("POST", "/functions/v1/%73tudent-assistant"),
            ("POST", "/functions/v1/student-assistant#secret"),
            ("GET", "/rest\\v1/profiles"),
            ("PUT", "/auth/v1/user"),
        ]:
            self.assertFalse(valid_target(method, path))
        self.assertRaises(ValueError, port, "abc")

if __name__ == "__main__":
    unittest.main()
