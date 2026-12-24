import unittest
from plan import make_plan, metadata, NIGHTLY_TAG, latest_nightly, declared_version
from prune import obsolete


class ReleasePlanTest(unittest.TestCase):
    def test_initial_stable_release(self):
        base = {"version": "2.0.0", "code": 0, "run": 0}
        first = make_plan(base, 1, "stable", "2.0.0")
        self.assertEqual((first["tag"], first["code"]), ("v2.0.0", 1))
        with self.assertRaises(ValueError):
            make_plan(base, 1, "nightly")

    def test_nightly_and_promotion(self):
        base = {"version": "2.0.0", "code": 1, "run": 0}
        first = make_plan(base, 7, "nightly")
        second = make_plan(base, 12, "nightly", nightly=first)
        stable = make_plan(base, 15, "stable", nightly=second)
        following = make_plan(stable, 19, "nightly", nightly=second)
        # Every nightly before a stable carries that stable's number, counted from 1.
        self.assertEqual([p["name"] for p in (first, second, stable, following)],
                         ["2.0.1-nightly.1", "2.0.1-nightly.2", "2.0.1", "2.0.2-nightly.1"])
        self.assertEqual([p["code"] for p in (first, second, stable, following)], [2, 3, 4, 5])
        self.assertTrue(NIGHTLY_TAG.fullmatch(first["tag"]))
        self.assertFalse(NIGHTLY_TAG.fullmatch(stable["tag"]))

    def test_a_version_raised_in_the_source_is_the_next_stable(self):
        base = {"version": "2.1.5", "code": 7, "run": 182}
        nightly = make_plan(base, 186, "nightly", declared="3.0.0")
        stable = make_plan(base, 190, "stable", nightly=nightly, declared="3.0.0")
        after = make_plan(stable, 195, "nightly", nightly=nightly, declared="3.0.0")
        self.assertEqual([p["name"] for p in (nightly, stable, after)],
                         ["3.0.0-nightly.1", "3.0.0", "3.0.1-nightly.1"])
        with self.assertRaises(ValueError):  # an older run cannot publish after a newer one
            make_plan(base, 185, "nightly", nightly=nightly, declared="3.0.0")

    def test_the_source_version_is_read(self):
        self.assertRegex(declared_version(), r"^\d+\.\d+\.\d+$")

    def test_invalid_versions_and_old_runs(self):
        base = {"version": "2.0.0", "code": 1, "run": 3}
        for run, version in [(3, ""), (4, "1.0.0"), (4, "2.0.1\nunsafe")]:
            with self.assertRaises(ValueError):
                make_plan(base, run, "stable", version)

    def test_prune_only_older_matching_nightlies(self):
        body = '<!-- ciel-release {"code":2,"channel":"nightly","version":"2.0.1","run":1} -->'
        release = {"tag_name": "v2.0.1-nightly.1", "prerelease": True, "body": body}
        self.assertTrue(obsolete(release, 2))
        self.assertFalse(obsolete(release, 1))
        self.assertFalse(obsolete({**release, "prerelease": False}, 2))
        self.assertFalse(obsolete({**release, "tag_name": "aimodels"}, 2))
        self.assertFalse(obsolete({**release, "tag_name": "v2.0.2-nightly.1"}, 2))
        # "run" is now the nightly's own number; the workflow run that made it is "ci".
        counted = {**release, "body": body.replace('"run":1', '"run":1,"ci":9')}
        self.assertFalse(obsolete(counted, 9))
        self.assertTrue(obsolete(counted, 10))

    def test_only_matching_published_nightlies_are_counted(self):
        base = {"version": "2.0.0", "code": 1, "run": 0}
        nightly = {"version": "2.0.1", "code": 2, "run": 7, "channel": "nightly"}
        import json
        release = {"tag_name": "v2.0.1-nightly.7", "prerelease": True,
                   "body": "<!-- ciel-release " + json.dumps(nightly) + " -->"}
        self.assertEqual(latest_nightly([release], base), nightly)
        self.assertIsNone(latest_nightly([{**release, "draft": True}, {**release, "tag_name": "aimodels"}], base))
        counted = {**nightly, "run": 1, "ci": 9}
        release = {"tag_name": "v2.0.1-nightly.1", "prerelease": True,
                   "body": "<!-- ciel-release " + json.dumps(counted) + " -->"}
        self.assertEqual(latest_nightly([release], {**base, "run": 3}), counted)

    def test_metadata(self):
        self.assertEqual(metadata('text <!-- ciel-release {"code":4} -->'), {"code": 4})
        self.assertIsNone(metadata("unrelated prerelease"))


if __name__ == "__main__":
    unittest.main()
