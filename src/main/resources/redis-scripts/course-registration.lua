-- KEYS[1]: course slot key (course:{course:courseId}:slot)
-- KEYS[2]: course registered students key (course:{course:courseId}:registered)
-- ARGV[1]: studentId
-- ARGV[2]: minimum slots required (usually 1)

local slotKey = KEYS[1]
local registeredKey = KEYS[2]
local studentId = ARGV[1]
local minSlots = tonumber(ARGV[2]) or 1


if redis.call('SISMEMBER', registeredKey, studentId) == 1 then
    return {2, "ENROLLED"}
end


local currentSlots = redis.call('GET', slotKey)
if not currentSlots then
    return {0, "NO_SLOTS_CONFIGURED"}
end

currentSlots = tonumber(currentSlots)
if currentSlots < minSlots then
    return {0, "NO_SLOTS_AVAILABLE"}
end


local newSlots = redis.call('DECR', slotKey)
if newSlots < 0 then

    redis.call('INCR', slotKey)
    return {0, "NO_SLOTS_AVAILABLE"}
end


redis.call('SADD', registeredKey, studentId)

return {1, "REGISTERED", newSlots}