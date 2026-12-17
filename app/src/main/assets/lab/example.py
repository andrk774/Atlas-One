def estimate(size, speed):
    if speed <= 0:
        return None
    return round(size / speed)

def remaining(queue):
    for size, speed in queue:
        seconds = estimate(size, speed)
        if seconds is None:
            print("Ожидание")
        else:
            print(seconds)
