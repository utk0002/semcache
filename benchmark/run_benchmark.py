"""
Measures how well the cache works. Run it AFTER `docker compose up`.

Step 1: ask each "original" question once      -> all MISSES (fills the cache)
Step 2: ask paraphrases of those questions     -> should be HITS
Step 3: ask unrelated questions                -> should be MISSES (a HIT here = wrong answer served)
Step 4: a different user asks an original      -> must be a MISS (proves per-user isolation)
"""
import time
import requests

GATEWAY = "http://localhost:8080"

GROUPS = [
    ("How do I reset my password?",
     ["I forgot my password, what should I do?", "What are the steps to reset my password?"]),
    ("What is the capital of France?",
     ["Which city is the capital of France?", "Tell me France's capital city."]),
    ("How can I cancel my subscription?",
     ["What is the way to cancel my subscription?", "I want to cancel my subscription, how?"]),
    ("How long does shipping take?",
     ["What is the delivery time for shipping?", "How many days until my order ships?"]),
    ("What payment methods do you accept?",
     ["Which payment options are available?", "How can I pay for my order?"]),
    ("How do I change my email address?",
     ["What is the way to update my email address?", "Where can I edit my email address?"]),
    ("What is machine learning?",
     ["Can you explain what machine learning is?", "Define machine learning."]),
    ("How do I delete my account?",
     ["What is the process to remove my account?", "I want to delete my account, how do I do it?"]),
    ("What are your opening hours?",
     ["When are you open?", "What time do you open and close?"]),
    ("How do I contact customer support?",
     ["What is the way to reach customer support?", "How can I talk to support?"]),
]

UNRELATED = [
    "What is the boiling point of water?",
    "Write a haiku about autumn.",
    "Who painted the Mona Lisa?",
    "How many legs does a spider have?",
    "What is the square root of 144?",
]


def ask(prompt, user):
    start = time.time()
    r = requests.post(
        f"{GATEWAY}/v1/chat/completions",
        json={"model": "mock", "messages": [{"role": "user", "content": prompt}]},
        headers={"X-User-Id": user},
        stream=True,
        timeout=120,
    )
    r.raise_for_status()
    _ = r.content  # read the whole stream
    return r.headers.get("X-Cache"), time.time() - start


def main():
    run_id = str(int(time.time()))  # fresh user each run so old cache entries don't interfere
    user = f"bench_{run_id}"
    other = f"other_{run_id}"
    requests.post(f"{GATEWAY}/stats/reset")

    print("Step 1: seeding the cache...")
    miss_times = [ask(q, user)[1] for q, _ in GROUPS]

    print("Step 2: sending paraphrases...")
    para_hits, para_total, hit_times = 0, 0, []
    for _, paraphrases in GROUPS:
        for p in paraphrases:
            status, t = ask(p, user)
            para_total += 1
            if status == "HIT":
                para_hits += 1
                hit_times.append(t)

    print("Step 3: sending unrelated questions...")
    false_hits = sum(1 for q in UNRELATED if ask(q, user)[0] == "HIT")

    print("Step 4: checking user isolation...")
    leaks = sum(1 for q, _ in GROUPS if ask(q, other)[0] == "HIT")

    avg = lambda xs: sum(xs) / len(xs) if xs else 0.0
    print("\n===== RESULTS =====")
    print(f"Paraphrase hit rate : {para_hits}/{para_total} = {100 * para_hits / para_total:.1f}%")
    print(f"False hits          : {false_hits}/{len(UNRELATED)} unrelated questions")
    print(f"Cross-user leaks    : {leaks}/{len(GROUPS)} (must be 0)")
    print(f"Avg latency MISS    : {avg(miss_times):.2f}s")
    print(f"Avg latency HIT     : {avg(hit_times):.2f}s")
    print(f"Gateway stats       : {requests.get(f'{GATEWAY}/stats').json()}")


if __name__ == "__main__":
    main()
