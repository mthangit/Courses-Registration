-- ARGV[1]: studentId
-- ARGV[2]: number of courses
-- ARGV[3..n]: courseIds

local studentId = ARGV[1]
local numCourses = tonumber(ARGV[2])
local results = {}

results = {}

for i = 1, numCourses do
    local courseId = ARGV[i + 2]
    local slotKey = "course:slot:" .. courseId
    local registeredKey = "course:registered:" .. courseId

    local alreadyRegistered = redis.call('SISMEMBER', registeredKey, studentId)
    if alreadyRegistered == 1 then
        results[i] = {courseId, 2, "ALREADY_ENROLLED"}
    else
        local currentSlots = redis.call('GET', slotKey)

        if not currentSlots or currentSlots == "" then
            results[i] = {courseId, 0, "NO_SLOTS_CONFIGURED"}
        else
            currentSlots = tonumber(currentSlots)
            if currentSlots < 1 then
                results[i] = {courseId, 0, "NO_SLOTS_AVAILABLE"}
            else
                local newSlots = redis.call('DECR', slotKey)

                if newSlots < 0 then
                    redis.call('INCR', slotKey)
                    results[i] = {courseId, 0, "NO_SLOTS_AVAILABLE"}
                else
                    redis.call('SADD', registeredKey, studentId)
                    results[i] = {courseId, 1, "REGISTERED", newSlots}
                end
            end
        end
    end
end

return results