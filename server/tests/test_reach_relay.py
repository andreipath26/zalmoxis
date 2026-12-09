import unittest
from server.src.reach_relay import command

class ReachRelayTest(unittest.TestCase):
    def test_allowed(self):
        self.assertEqual(command("youtube","subtitle","jNQXAC9IVRw")[:3],["youtube","subtitle","jNQXAC9IVRw"])
        self.assertEqual(command("web","search","public topic")[:3],["web","search","public topic"])
    def test_rejects(self):
        for args in [("youtube","transcribe","jNQXAC9IVRw"),("web","search","--help"),("web","read","https://localhost"),("youtube","subtitle","not a video"),("reddit","login","test")]:
            with self.assertRaises(ValueError):
                command(*args)
